package com.sportive.restock;

import com.sportive.common.ApiException;
import com.sportive.notification.NotificationService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 재입고 알림 (RST-001 ~ RST-004, BR-029).
 * 품절 옵션 단위로 신청하고, 재고가 0 → 1 이상이 되는 순간(재고를 바꾼 트랜잭션 안에서) 신청자 알림함에 한 번 등록한 뒤
 * 신청을 NOTIFIED 로 바꾼다. 회원당 진행 중 신청은 최대 20건.
 */
@Service
public class RestockService {

	public static final int MAX_WAITING = 20;

	public enum Status {
		WAITING, NOTIFIED, CANCELLED
	}

	public record RestockRequestDto(Long requestId, Long optionId, Long productId, String productName, String color, String size,
			Status status, Instant createdAt) {
	}

	private static final String SELECT = """
			SELECT r.request_id, r.option_id, o.product_id, p.name, o.color, o.size, r.status, r.created_at
			FROM restock_request r JOIN product_option o ON o.option_id = r.option_id JOIN product p ON p.product_id = o.product_id
			""";

	private final NamedParameterJdbcTemplate jdbc;
	private final NotificationService notificationService;

	public RestockService(NamedParameterJdbcTemplate jdbc, NotificationService notificationService) {
		this.jdbc = jdbc;
		this.notificationService = notificationService;
	}

	/** 내 진행 중 신청 (productId 를 주면 그 상품만) — 상품 상세에서 "신청 완료" 표시용 */
	@Transactional(readOnly = true)
	public List<RestockRequestDto> mine(Long memberId, Long productId) {
		var p = new MapSqlParameterSource("m", memberId).addValue("product", productId);
		return jdbc.query(SELECT + " WHERE r.member_id = :m AND r.status = 'WAITING'"
				+ (productId == null ? "" : " AND o.product_id = :product") + " ORDER BY r.request_id DESC", p, (rs, i) -> map(rs));
	}

	@Transactional
	public RestockRequestDto request(Long memberId, Long optionId) {
		if (optionId == null) {
			throw ApiException.validation("옵션을 선택해 주세요.", "optionId", "필수");
		}
		jdbc.queryForList("SELECT member_id FROM member WHERE member_id = :m FOR UPDATE", Map.of("m", memberId)); // 동시 신청 한도
		List<Map<String, Object>> opt = jdbc.queryForList("""
				SELECT o.stock, p.status FROM product_option o JOIN product p ON p.product_id = o.product_id WHERE o.option_id = :o""",
				Map.of("o", optionId));
		if (opt.isEmpty()) {
			throw ApiException.notFound("OPTION_NOT_FOUND", "옵션을 찾을 수 없습니다.");
		}
		if (!"ON_SALE".equals(opt.get(0).get("status"))) {
			throw ApiException.conflict("PRODUCT_NOT_ON_SALE", "판매가 종료된 상품은 재입고 알림을 신청할 수 없습니다.");
		}
		if (((Number) opt.get(0).get("stock")).intValue() > 0) {
			throw ApiException.conflict("RESTOCK_NOT_SOLD_OUT", "품절된 옵션만 재입고 알림을 신청할 수 있습니다.");
		}
		var p = new MapSqlParameterSource("m", memberId).addValue("o", optionId);
		List<RestockRequestDto> existing = jdbc.query(SELECT + " WHERE r.member_id = :m AND r.option_id = :o AND r.status = 'WAITING'", p,
				(rs, i) -> map(rs));
		if (!existing.isEmpty()) {
			return existing.get(0); // 이미 신청함 — 같은 결과
		}
		Integer waiting = jdbc.queryForObject("SELECT COUNT(*) FROM restock_request WHERE member_id = :m AND status = 'WAITING'", p,
				Integer.class);
		if (waiting != null && waiting >= MAX_WAITING) {
			throw ApiException.conflict("RESTOCK_LIMIT", "재입고 알림은 최대 " + MAX_WAITING + "건까지 신청할 수 있습니다.");
		}
		Long id = jdbc.queryForObject("INSERT INTO restock_request (member_id, option_id) VALUES (:m, :o) RETURNING request_id", p, Long.class);
		return jdbc.query(SELECT + " WHERE r.request_id = :id", Map.of("id", id), (rs, i) -> map(rs)).get(0);
	}

	@Transactional
	public void cancel(Long memberId, Long requestId) {
		int n = jdbc.update("UPDATE restock_request SET status = 'CANCELLED' WHERE request_id = :r AND member_id = :m AND status = 'WAITING'",
				Map.of("r", requestId, "m", memberId));
		if (n == 0) {
			throw ApiException.notFound("RESTOCK_NOT_FOUND", "진행 중인 재입고 알림 신청이 없습니다.");
		}
	}

	/**
	 * RST-002: 재고가 0 에서 1 이상이 되면 호출한다 (재고를 바꾼 트랜잭션 안에서).
	 * 대기 중 신청자에게 알림을 만들고 신청을 NOTIFIED 로 바꾼다. 알림을 만든 수를 돌려준다.
	 */
	@Transactional
	public int onRestocked(Long optionId) {
		List<RestockRequestDto> waiting = jdbc.query(SELECT + " WHERE r.option_id = :o AND r.status = 'WAITING' ORDER BY r.request_id FOR UPDATE OF r",
				Map.of("o", optionId), (rs, i) -> map(rs));
		for (RestockRequestDto r : waiting) {
			notificationService.create(memberIdOf(r.requestId()), NotificationService.Type.RESTOCK, "재입고 알림",
					"%s (%s / %s) 상품이 다시 입고되었어요.".formatted(r.productName(), r.color(), r.size()), "/products/" + r.productId());
		}
		if (!waiting.isEmpty()) {
			jdbc.update("UPDATE restock_request SET status = 'NOTIFIED', notified_at = now() WHERE option_id = :o AND status = 'WAITING'",
					Map.of("o", optionId));
		}
		return waiting.size();
	}

	private Long memberIdOf(Long requestId) {
		return jdbc.queryForObject("SELECT member_id FROM restock_request WHERE request_id = :r", Map.of("r", requestId), Long.class);
	}

	private static RestockRequestDto map(java.sql.ResultSet rs) throws java.sql.SQLException {
		return new RestockRequestDto(rs.getLong("request_id"), rs.getLong("option_id"), rs.getLong("product_id"), rs.getString("name"),
				rs.getString("color"), rs.getString("size"), Status.valueOf(rs.getString("status")),
				rs.getObject("created_at", OffsetDateTime.class).toInstant());
	}
}
