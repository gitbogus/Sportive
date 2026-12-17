package com.sportive.admin;

import com.sportive.admin.AdminDtos.CategorySales;
import com.sportive.admin.AdminDtos.DailySales;
import com.sportive.admin.AdminDtos.InventoryRow;
import com.sportive.admin.AdminDtos.LowStock;
import com.sportive.admin.AdminDtos.MemberRow;
import com.sportive.admin.AdminDtos.TopProduct;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.member.Member;
import com.sportive.member.MemberDtos.MemberDto;
import com.sportive.order.OrderStatus;
import com.sportive.product.Product;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 관리자 화면 집계 SQL. 날짜는 모두 Asia/Seoul 기준이며 테스트 주문(is_test)은 매출 집계에서 제외한다 (ADM-006).
 */
@Repository
public class AdminQueryDao {

	private static final String SEOUL_DATE = "(%s AT TIME ZONE 'Asia/Seoul')::date";
	private static final String PAID = OrderStatus.PAID_STATUSES.stream().map(s -> "'" + s.name() + "'").collect(Collectors.joining(","));
	private static final String PAID_NOT_REFUNDED = OrderStatus.PAID_STATUSES.stream().filter(s -> s != OrderStatus.REFUNDED)
			.map(s -> "'" + s.name() + "'").collect(Collectors.joining(","));

	private final NamedParameterJdbcTemplate jdbc;

	public AdminQueryDao(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	private static String seoulDate(String column) {
		return SEOUL_DATE.formatted(column);
	}

	private long count(String sql, MapSqlParameterSource params) {
		Long n = jdbc.queryForObject(sql, params, Long.class);
		return n == null ? 0 : n;
	}

	// ── 대시보드 ──

	public long memberCount() {
		return count("SELECT COUNT(*) FROM member WHERE role = 'USER' AND status <> 'WITHDRAWN'", new MapSqlParameterSource());
	}

	public long newMembersOn(LocalDate day) {
		return count("SELECT COUNT(*) FROM member WHERE role = 'USER' AND " + seoulDate("created_at") + " = :day",
				new MapSqlParameterSource("day", day));
	}

	public long ordersOn(LocalDate day) {
		return count("SELECT COUNT(*) FROM orders WHERE NOT is_test AND " + seoulDate("ordered_at") + " = :day",
				new MapSqlParameterSource("day", day));
	}

	public long countOrders(OrderStatus status) {
		return count("SELECT COUNT(*) FROM orders WHERE NOT is_test AND status = :status", new MapSqlParameterSource("status", status.name()));
	}

	public List<Long> recentOrderIds(int limit) {
		return jdbc.queryForList("SELECT order_id FROM orders WHERE NOT is_test ORDER BY ordered_at DESC, order_id DESC LIMIT :limit",
				new MapSqlParameterSource("limit", limit), Long.class);
	}

	private static final String LOW_STOCK_FROM = """
			FROM product_option o JOIN product p ON p.product_id = o.product_id
			WHERE p.status = 'ON_SALE' AND o.stock <= :threshold
			""";

	public List<LowStock> lowStock(int limit) {
		return jdbc.query("SELECT o.option_id, p.product_id, p.name, o.color, o.size, o.stock " + LOW_STOCK_FROM
				+ " ORDER BY o.stock, o.option_id LIMIT :limit",
				new MapSqlParameterSource("threshold", Rules.LOW_STOCK_THRESHOLD).addValue("limit", limit),
				(rs, i) -> new LowStock(rs.getLong("option_id"), rs.getLong("product_id"), rs.getString("name"),
						rs.getString("color") + " / " + rs.getString("size"), rs.getInt("stock")));
	}

	public long lowStockCount() {
		return count("SELECT COUNT(*) " + LOW_STOCK_FROM, new MapSqlParameterSource("threshold", Rules.LOW_STOCK_THRESHOLD));
	}

	// ── 매출 ──

	/** 일별: 결제 주문 수·결제 금액(주문일 기준)과 환불 금액(환불일 기준). 매출 = 결제 − 환불 */
	public List<DailySales> dailySales(LocalDate from, LocalDate to) {
		String sql = """
				WITH days AS (
				    SELECT d::date AS day FROM generate_series(CAST(:from AS date), CAST(:to AS date), interval '1 day') d
				), paid AS (
				    SELECT %s AS day, COUNT(*) AS cnt, SUM(total_amount) AS amount
				    FROM orders WHERE NOT is_test AND status IN (%s)
				      AND ordered_at >= CAST(:from AS date) - interval '1 day' AND ordered_at < CAST(:to AS date) + interval '2 day'
				    GROUP BY 1
				), refund AS (
				    SELECT %s AS day, SUM(o.total_amount - COALESCE(c.return_fee, 0)) AS amount
				    FROM orders o JOIN order_status_history h ON h.order_id = o.order_id AND h.to_status = 'REFUNDED'
				    LEFT JOIN order_claim c ON c.order_id = o.order_id AND c.type = 'RETURN' AND c.status = 'COMPLETED'
				    WHERE NOT o.is_test
				      AND h.changed_at >= CAST(:from AS date) - interval '1 day' AND h.changed_at < CAST(:to AS date) + interval '2 day'
				    GROUP BY 1
				)
				SELECT days.day, COALESCE(paid.cnt, 0) AS cnt, COALESCE(paid.amount, 0) AS sales, COALESCE(refund.amount, 0) AS refund
				FROM days LEFT JOIN paid ON paid.day = days.day LEFT JOIN refund ON refund.day = days.day
				ORDER BY days.day
				""".formatted(seoulDate("ordered_at"), PAID, seoulDate("h.changed_at"));
		return jdbc.query(sql, new MapSqlParameterSource("from", from).addValue("to", to),
				(rs, i) -> new DailySales(rs.getObject("day", LocalDate.class), rs.getInt("cnt"), rs.getLong("sales"), rs.getLong("refund")));
	}

	private static final String SOLD_ITEMS = """
			FROM order_item oi JOIN orders o ON o.order_id = oi.order_id
			WHERE NOT o.is_test AND o.status IN (%s) AND %s BETWEEN :from AND :to
			""";

	public List<TopProduct> topProducts(LocalDate from, LocalDate to, int limit) {
		String sql = "SELECT oi.product_id, MAX(oi.product_name) AS name, SUM(oi.quantity) AS qty, SUM(oi.line_amount) AS amount "
				+ SOLD_ITEMS.formatted(PAID_NOT_REFUNDED, seoulDate("o.ordered_at"))
				+ " GROUP BY oi.product_id ORDER BY qty DESC, amount DESC LIMIT :limit";
		return jdbc.query(sql, new MapSqlParameterSource("from", from).addValue("to", to).addValue("limit", limit),
				(rs, i) -> new TopProduct(rs.getLong("product_id"), rs.getString("name"), rs.getLong("qty"), rs.getLong("amount")));
	}

	/** 대분류 기준 카테고리별 매출 */
	public List<CategorySales> salesByCategory(LocalDate from, LocalDate to) {
		String sql = "SELECT rc.category_id, rc.name, SUM(oi.quantity) AS qty, SUM(oi.line_amount) AS amount "
				+ SOLD_ITEMS.formatted(PAID_NOT_REFUNDED, seoulDate("o.ordered_at")).replace("WHERE",
						"JOIN product p ON p.product_id = oi.product_id JOIN category sc ON sc.category_id = p.category_id "
								+ "JOIN category rc ON rc.category_id = COALESCE(sc.parent_id, sc.category_id) WHERE")
				+ " GROUP BY rc.category_id, rc.name ORDER BY amount DESC";
		return jdbc.query(sql, new MapSqlParameterSource("from", from).addValue("to", to),
				(rs, i) -> new CategorySales(rs.getLong("category_id"), rs.getString("name"), rs.getLong("qty"), rs.getLong("amount")));
	}

	// ── 재고 ──

	public PageResponse<InventoryRow> inventory(String q, boolean lowOnly, Integer page) {
		List<String> where = new ArrayList<>();
		MapSqlParameterSource params = new MapSqlParameterSource();
		if (q != null && !q.isBlank()) {
			where.add("(LOWER(p.name) LIKE :kw OR LOWER(p.product_code) LIKE :kw)");
			params.addValue("kw", Rules.likePattern(q.trim()));
		}
		if (lowOnly) {
			where.add("o.stock <= :threshold");
			params.addValue("threshold", Rules.LOW_STOCK_THRESHOLD);
		}
		String from = " FROM product_option o JOIN product p ON p.product_id = o.product_id"
				+ (where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where));
		PageResponse.Slice slice = PageResponse.Slice.of(page, 20, 20, count("SELECT COUNT(*)" + from, params));
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		String order = (lowOnly ? "o.stock ASC, " : "") + "p.product_id DESC, o.option_id ASC";
		List<InventoryRow> rows = jdbc.query(
				"SELECT o.option_id, p.product_id, p.product_code, p.name, o.size, o.color, o.stock, p.status,"
						+ " (SELECT COUNT(*) FROM restock_request r WHERE r.option_id = o.option_id AND r.status = 'WAITING') AS restock_waiting" + from + " ORDER BY " + order
						+ " LIMIT :limit OFFSET :offset",
				params, (rs, i) -> new InventoryRow(rs.getLong("option_id"), rs.getLong("product_id"), rs.getString("product_code"),
						rs.getString("name"), rs.getString("size"), rs.getString("color"), rs.getInt("stock"),
						Product.Status.valueOf(rs.getString("status")), rs.getInt("restock_waiting")));
		return slice.wrap(rows);
	}

	// ── 주문 ──

	public record IdPage(List<Long> ids, PageResponse.Slice slice) {
	}

	public IdPage orderIds(String keyword, LocalDate from, LocalDate to, OrderStatus status, Integer page) {
		List<String> where = new ArrayList<>();
		MapSqlParameterSource params = new MapSqlParameterSource();
		if (keyword != null && !keyword.isBlank()) {
			where.add("(LOWER(o.order_no) LIKE :kw OR LOWER(m.login_id) LIKE :kw)");
			params.addValue("kw", Rules.likePattern(keyword.trim()));
		}
		if (status != null) {
			where.add("o.status = :status");
			params.addValue("status", status.name());
		}
		if (from != null) {
			where.add(seoulDate("o.ordered_at") + " >= :from");
			params.addValue("from", from);
		}
		if (to != null) {
			where.add(seoulDate("o.ordered_at") + " <= :to");
			params.addValue("to", to);
		}
		String sql = " FROM orders o JOIN member m ON m.member_id = o.member_id" + (where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where));
		PageResponse.Slice slice = PageResponse.Slice.of(page, 20, 20, count("SELECT COUNT(*)" + sql, params));
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<Long> ids = jdbc.queryForList("SELECT o.order_id" + sql + " ORDER BY o.ordered_at DESC, o.order_id DESC LIMIT :limit OFFSET :offset",
				params, Long.class);
		return new IdPage(ids, slice);
	}

	// ── 회원 ──

	public PageResponse<MemberRow> members(String keyword, LocalDate from, LocalDate to, Integer page) {
		List<String> where = new ArrayList<>();
		MapSqlParameterSource params = new MapSqlParameterSource();
		if (keyword != null && !keyword.isBlank()) {
			where.add("(LOWER(m.login_id) LIKE :kw OR LOWER(m.name) LIKE :kw)");
			params.addValue("kw", Rules.likePattern(keyword.trim()));
		}
		if (from != null) {
			where.add(seoulDate("m.created_at") + " >= :from");
			params.addValue("from", from);
		}
		if (to != null) {
			where.add(seoulDate("m.created_at") + " <= :to");
			params.addValue("to", to);
		}
		String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
		PageResponse.Slice slice = PageResponse.Slice.of(page, 20, 20, count("SELECT COUNT(*) FROM member m" + cond, params));
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		String sql = """
				SELECT m.*, COALESCE(s.cnt, 0) AS order_count, COALESCE(s.paid, 0) AS total_paid
				FROM member m
				LEFT JOIN (SELECT member_id, COUNT(*) AS cnt,
				                  SUM(CASE WHEN status IN (%s) THEN total_amount ELSE 0 END) AS paid
				           FROM orders GROUP BY member_id) s ON s.member_id = m.member_id
				""".formatted(PAID_NOT_REFUNDED) + cond + " ORDER BY m.member_id DESC LIMIT :limit OFFSET :offset";
		List<MemberRow> rows = jdbc.query(sql, params, (rs, i) -> new MemberRow(
				new MemberDto(rs.getLong("member_id"), rs.getString("login_id"), rs.getString("name"), rs.getString("email"),
						rs.getString("phone"), Member.Role.valueOf(rs.getString("role")), Member.Status.valueOf(rs.getString("status")),
						rs.getObject("created_at", OffsetDateTime.class).toInstant()),
				rs.getInt("order_count"), rs.getLong("total_paid")));
		return slice.wrap(rows);
	}
}
