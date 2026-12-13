package com.sportive.product;

import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.product.ProductDtos.AdminProductRow;
import com.sportive.product.ProductDtos.ProductSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 상품 요약(평점·리뷰 수·품절 여부 포함) 조회 — 집계가 섞여 있어 SQL 로 직접 조회한다.
 * 숨김 리뷰는 평점·리뷰 수에서 제외한다.
 */
@Repository
public class ProductQueryDao {

	private static final String FROM = """
			FROM product p
			LEFT JOIN (SELECT product_id, COUNT(*) AS cnt, ROUND(AVG(rating)::numeric, 1) AS avg_rating
			           FROM review WHERE NOT is_hidden GROUP BY product_id) r ON r.product_id = p.product_id
			LEFT JOIN (SELECT product_id, SUM(stock) AS total_stock, COUNT(*) AS option_count, BOOL_OR(stock > 0) AS in_stock
			           FROM product_option GROUP BY product_id) s ON s.product_id = p.product_id
			""";

	private static final String SELECT = """
			SELECT p.product_id, p.product_code, p.name, p.brand, p.price, p.category_id, p.status, p.sales_count, p.wish_count, p.created_at,
			       COALESCE(r.cnt, 0) AS review_count, COALESCE(r.avg_rating, 0) AS avg_rating,
			       COALESCE(s.total_stock, 0) AS total_stock, COALESCE(s.option_count, 0) AS option_count,
			       NOT COALESCE(s.in_stock, FALSE) AS sold_out,
			       (SELECT o.color FROM product_option o WHERE o.product_id = p.product_id ORDER BY o.option_id LIMIT 1) AS main_color,
			       (SELECT COUNT(*) FROM product px WHERE px.category_id = p.category_id AND px.product_id < p.product_id) AS art_index
			""" + FROM;

	/** Product.artIndex 와 같은 값 (Hibernate 가 category_id·product_id 앞에 별칭을 붙인다) */
	public static final String ART_INDEX_FORMULA = "(SELECT COUNT(*) FROM product px WHERE px.category_id = category_id AND px.product_id < product_id)";

	private static final Map<String, String> ORDER_BY = Map.of(
			"latest", "p.created_at DESC, p.product_id DESC",
			"priceAsc", "p.price ASC, p.product_id DESC",
			"priceDesc", "p.price DESC, p.product_id DESC",
			"popular", "p.sales_count DESC, p.product_id DESC");

	private final NamedParameterJdbcTemplate jdbc;

	public ProductQueryDao(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 동적 WHERE 조건 */
	public static final class Filter {
		private final List<String> where = new ArrayList<>();
		private final MapSqlParameterSource params = new MapSqlParameterSource();

		public Filter onSaleOnly() {
			where.add("p.status = 'ON_SALE'");
			return this;
		}

		public Filter status(Product.Status status) {
			if (status != null) {
				where.add("p.status = :status");
				params.addValue("status", status.name());
			}
			return this;
		}

		public Filter categories(Collection<Long> ids) {
			if (ids != null) {
				where.add("p.category_id IN (:cats)");
				params.addValue("cats", ids.isEmpty() ? List.of(-1L) : ids);
			}
			return this;
		}

		/** 상품명·브랜드(또는 상품 코드) 부분 일치, 대소문자 무시 */
		public Filter keyword(String keyword, boolean includeCode) {
			if (keyword != null && !keyword.isBlank()) {
				String second = includeCode ? "p.product_code" : "p.brand";
				where.add("(LOWER(p.name) LIKE :kw OR LOWER(" + second + ") LIKE :kw)");
				params.addValue("kw", Rules.likePattern(keyword.trim()));
			}
			return this;
		}

		public Filter priceBetween(Integer min, Integer max) {
			if (min != null) {
				where.add("p.price >= :minPrice");
				params.addValue("minPrice", min);
			}
			if (max != null) {
				where.add("p.price <= :maxPrice");
				params.addValue("maxPrice", max);
			}
			return this;
		}

		public Filter brands(List<String> brands) {
			if (brands != null && !brands.isEmpty()) {
				where.add("p.brand IN (:brands)");
				params.addValue("brands", brands);
			}
			return this;
		}

		public Filter excludeSoldOut(boolean exclude) {
			if (exclude) {
				where.add("COALESCE(s.in_stock, FALSE)");
			}
			return this;
		}

		public Filter productIds(Collection<Long> ids) {
			where.add("p.product_id IN (:ids)");
			params.addValue("ids", ids.isEmpty() ? List.of(-1L) : ids);
			return this;
		}

		String sql() {
			return where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
		}
	}

	public long count(Filter f) {
		Long n = jdbc.queryForObject("SELECT COUNT(*) " + FROM + f.sql(), f.params, Long.class);
		return n == null ? 0 : n;
	}

	public PageResponse<ProductSummary> page(Filter f, String sort, Integer page, Integer size, int defaultSize) {
		PageResponse.Slice slice = PageResponse.Slice.of(page, size, defaultSize, count(f));
		return slice.wrap(list(f, ORDER_BY.getOrDefault(sort == null ? "latest" : sort, ORDER_BY.get("latest")), slice));
	}

	public PageResponse<AdminProductRow> adminPage(Filter f, Integer page) {
		PageResponse.Slice slice = PageResponse.Slice.of(page, 20, 20, count(f));
		f.params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<AdminProductRow> rows = jdbc.query(SELECT + f.sql() + " ORDER BY p.product_id DESC LIMIT :limit OFFSET :offset", f.params,
				(rs, i) -> new AdminProductRow(map(rs), rs.getInt("total_stock"), rs.getInt("option_count")));
		return slice.wrap(rows);
	}

	private List<ProductSummary> list(Filter f, String orderBy, PageResponse.Slice slice) {
		f.params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		return jdbc.query(SELECT + f.sql() + " ORDER BY " + orderBy + " LIMIT :limit OFFSET :offset", f.params, (rs, i) -> map(rs));
	}

	public Optional<ProductSummary> findSummary(Long productId) {
		Filter f = new Filter().productIds(List.of(productId));
		return jdbc.query(SELECT + f.sql(), f.params, (rs, i) -> map(rs)).stream().findFirst();
	}

	/**
	 * 검색 자동완성 (UX-001): 판매 중 상품의 브랜드(최대 3개) + 상품명. 앞부분이 일치하는 것을 먼저, 그다음 인기순.
	 */
	public List<ProductDtos.Suggestion> suggest(String keyword, int limit) {
		var p = new MapSqlParameterSource("kw", Rules.likePattern(keyword))
				.addValue("prefix", Rules.likePattern(keyword).substring(1)).addValue("limit", limit);
		List<ProductDtos.Suggestion> brands = jdbc.query("""
				SELECT brand FROM product WHERE status = 'ON_SALE' AND LOWER(brand) LIKE :kw
				GROUP BY brand ORDER BY (LOWER(brand) LIKE :prefix) DESC, SUM(sales_count) DESC, brand LIMIT 3""", p,
				(rs, i) -> new ProductDtos.Suggestion("BRAND", rs.getString("brand"), null, null));
		p.addValue("rest", limit - brands.size());
		List<ProductDtos.Suggestion> products = jdbc.query("""
				SELECT product_id, name, brand FROM product WHERE status = 'ON_SALE' AND LOWER(name) LIKE :kw
				ORDER BY (LOWER(name) LIKE :prefix) DESC, sales_count DESC, product_id DESC LIMIT :rest""", p,
				(rs, i) -> new ProductDtos.Suggestion("PRODUCT", rs.getString("name"), rs.getLong("product_id"), rs.getString("brand")));
		List<ProductDtos.Suggestion> all = new ArrayList<>(brands);
		all.addAll(products);
		return all;
	}

	/** 여러 상품 요약 (순서 보장 안 함) */
	public List<ProductSummary> summaries(Collection<Long> productIds) {
		if (productIds.isEmpty()) {
			return List.of();
		}
		Filter f = new Filter().productIds(productIds);
		return jdbc.query(SELECT + f.sql(), f.params, (rs, i) -> map(rs));
	}

	private static ProductSummary map(ResultSet rs) throws SQLException {
		return new ProductSummary(
				rs.getLong("product_id"),
				rs.getString("product_code"),
				rs.getString("name"),
				rs.getString("brand"),
				rs.getInt("price"),
				rs.getLong("category_id"),
				Product.Status.valueOf(rs.getString("status")),
				rs.getInt("sales_count"),
				rs.getDouble("avg_rating"),
				rs.getInt("review_count"),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(),
				rs.getBoolean("sold_out"),
				rs.getString("main_color"),
				rs.getInt("art_index"),
				rs.getInt("wish_count"));
	}
}
