package com.sportive.wishlist;

import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.product.ProductDtos.ProductSummary;
import com.sportive.product.ProductQueryDao;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 찜 (WSH-001 ~ WSH-004).
 * 추가(PUT)·해제(DELETE)는 몇 번을 불러도 결과가 같다. 화면은 현재 상태를 보고 둘 중 하나를 부른다.
 * 판매 중지 상품도 목록에 남기고 화면에서 "판매 종료"로 표시한다 (BR-028).
 */
@Service
public class WishlistService {

	public static final int MAX_WISHES = 200;

	public record WishItem(ProductSummary product, Instant wishedAt) {
	}

	public record WishState(Long productId, boolean wished, int wishCount) {
	}

	private final NamedParameterJdbcTemplate jdbc;
	private final ProductQueryDao productQueryDao;

	public WishlistService(NamedParameterJdbcTemplate jdbc, ProductQueryDao productQueryDao) {
		this.jdbc = jdbc;
		this.productQueryDao = productQueryDao;
	}

	@Transactional(readOnly = true)
	public PageResponse<WishItem> list(Long memberId, Integer page, Integer size) {
		var p = new MapSqlParameterSource("m", memberId);
		Long total = jdbc.queryForObject("SELECT COUNT(*) FROM wishlist WHERE member_id = :m", p, Long.class);
		PageResponse.Slice slice = PageResponse.Slice.of(page, size, 20, total == null ? 0 : total);
		p.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<Map<String, Object>> rows = jdbc.queryForList("""
				SELECT product_id, created_at FROM wishlist WHERE member_id = :m
				ORDER BY created_at DESC, wish_id DESC LIMIT :limit OFFSET :offset""", p);
		List<Long> ids = rows.stream().map(r -> ((Number) r.get("product_id")).longValue()).toList();
		Map<Long, ProductSummary> products = productQueryDao.summaries(ids).stream()
				.collect(Collectors.toMap(ProductSummary::productId, Function.identity()));
		return slice.wrap(rows.stream()
				.map(r -> new WishItem(products.get(((Number) r.get("product_id")).longValue()),
						((java.sql.Timestamp) r.get("created_at")).toInstant()))
				.toList());
	}

	/** 목록 화면에서 하트를 채우기 위한 내 찜 상품 번호 (최대 200개) */
	@Transactional(readOnly = true)
	public List<Long> productIds(Long memberId) {
		return jdbc.queryForList("SELECT product_id FROM wishlist WHERE member_id = :m ORDER BY wish_id",
				Map.of("m", memberId), Long.class);
	}

	@Transactional
	public WishState add(Long memberId, Long productId) {
		lockMember(memberId);
		int count = productWishCount(productId); // 없는 상품이면 404
		boolean exists = Boolean.TRUE.equals(jdbc.queryForObject(
				"SELECT EXISTS (SELECT 1 FROM wishlist WHERE member_id = :m AND product_id = :p)", params(memberId, productId), Boolean.class));
		if (exists) {
			return new WishState(productId, true, count);
		}
		Integer mine = jdbc.queryForObject("SELECT COUNT(*) FROM wishlist WHERE member_id = :m", Map.of("m", memberId), Integer.class);
		if (mine != null && mine >= MAX_WISHES) {
			throw ApiException.conflict("WISHLIST_LIMIT", "찜은 최대 " + MAX_WISHES + "개까지 할 수 있습니다. 찜 목록을 정리해 주세요.");
		}
		jdbc.update("INSERT INTO wishlist (member_id, product_id) VALUES (:m, :p)", params(memberId, productId));
		return new WishState(productId, true, changeCount(productId, 1));
	}

	@Transactional
	public WishState remove(Long memberId, Long productId) {
		int count = productWishCount(productId);
		int deleted = jdbc.update("DELETE FROM wishlist WHERE member_id = :m AND product_id = :p", params(memberId, productId));
		return new WishState(productId, false, deleted == 0 ? count : changeCount(productId, -1));
	}

	/** 같은 회원의 동시 추가로 200개 한도를 넘지 않도록 회원 행을 잠근다 */
	private void lockMember(Long memberId) {
		jdbc.queryForList("SELECT member_id FROM member WHERE member_id = :m FOR UPDATE", Map.of("m", memberId));
	}

	private int productWishCount(Long productId) {
		List<Integer> c = jdbc.queryForList("SELECT wish_count FROM product WHERE product_id = :p", Map.of("p", productId), Integer.class);
		if (c.isEmpty()) {
			throw ApiException.notFound("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다.");
		}
		return c.get(0);
	}

	private int changeCount(Long productId, int delta) {
		return jdbc.queryForObject("UPDATE product SET wish_count = GREATEST(wish_count + :d, 0) WHERE product_id = :p RETURNING wish_count",
				Map.of("d", delta, "p", productId), Integer.class);
	}

	private static Map<String, Object> params(Long memberId, Long productId) {
		return Map.of("m", memberId, "p", productId);
	}
}
