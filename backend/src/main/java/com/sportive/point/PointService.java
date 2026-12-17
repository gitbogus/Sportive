package com.sportive.point;

import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.order.Order;
import com.sportive.point.PointDtos.PointHistoryDto;
import com.sportive.point.PointDtos.PointSummary;
import com.sportive.security.AuthMember;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 적립금 (docs/design/coupon_point.md PNT-001 ~ PNT-009, BR-014 · 015 · 019 · 020 · 021).
 *
 * <p>잔액은 member.point_balance, 내역은 point_history 원장에 남긴다. 잔액을 바꾸는 모든 처리는 회원 행을 먼저 잠근다(FOR UPDATE).
 * 적립분(EARN)마다 남은 금액(remaining)과 유효기간을 두고, 사용 · 회수는 유효기간이 빠른 적립분부터 차감한다(FIFO).
 * 유효기간이 지난 적립분은 잔액을 읽거나 바꾸기 전에 그 회원 것부터 소멸 처리하고, 매일 배치로도 한 번 더 정리한다.
 */
@Service
@Transactional
public class PointService {

	public static final int SIGNUP_POINT = 3_000;
	public static final int REVIEW_POINT = 500;
	/** BR-014: 보유 1,000원 이상일 때 100원 단위로 사용 */
	public static final int MIN_USABLE_BALANCE = 1_000;
	public static final int USE_UNIT = 100;
	/** BR-015: 카드 결제 금액은 최소 1,000원 */
	public static final int MIN_CARD_AMOUNT = 1_000;
	public static final int VALID_DAYS = 365;
	public static final int EXPIRING_SOON_DAYS = 30;
	public static final int MAX_ADMIN_AMOUNT = 1_000_000;

	private final NamedParameterJdbcTemplate jdbc;
	private final AuditLogService audit;

	public PointService(NamedParameterJdbcTemplate jdbc, AuditLogService audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	/** BR-015: (상품 합계 + 배송비 − 쿠폰 할인) − 1,000원까지, 100원 단위. 보유 1,000원 미만이면 0 */
	public static int maxUsable(int balance, int payableBeforePoint) {
		if (balance < MIN_USABLE_BALANCE) {
			return 0;
		}
		int limit = Math.min(balance, payableBeforePoint - MIN_CARD_AMOUNT);
		return Math.max(0, limit / USE_UNIT * USE_UNIT);
	}

	/** PNT-001: (상품 합계 − 쿠폰 할인 − 적립금 사용) × 1%, 원 단위 버림 */
	public static int purchaseEarn(int itemsAmount, int couponDiscount, int pointUsed) {
		return Math.max(0, itemsAmount - couponDiscount - pointUsed) / 100;
	}

	// ───────────────────────── 조회 ─────────────────────────

	/** PNT-009 */
	public PointSummary summary(Long memberId) {
		Instant now = Instant.now();
		lockBalance(memberId);
		expireDue(memberId, now, "SYSTEM");
		Instant until = now.plus(Duration.ofDays(EXPIRING_SOON_DAYS));
		Integer soon = jdbc.queryForObject("""
				SELECT COALESCE(SUM(remaining), 0) FROM point_history
				WHERE member_id = :m AND type = 'EARN' AND remaining > 0 AND expires_at <= :until
				""", new MapSqlParameterSource("m", memberId).addValue("until", Timestamp.from(until)), Integer.class);
		return new PointSummary(balance(memberId), soon == null ? 0 : soon, until, MIN_USABLE_BALANCE, USE_UNIT);
	}

	@Transactional(readOnly = true)
	public int balance(Long memberId) {
		Integer b = jdbc.queryForObject("SELECT point_balance FROM member WHERE member_id = :m", Map.of("m", memberId), Integer.class);
		return b == null ? 0 : b;
	}

	@Transactional(readOnly = true)
	public PageResponse<PointHistoryDto> history(Long memberId, Integer page, Integer size) {
		var params = new MapSqlParameterSource("m", memberId);
		Long total = jdbc.queryForObject("SELECT COUNT(*) FROM point_history WHERE member_id = :m", params, Long.class);
		var slice = PageResponse.Slice.of(page, size, 20, total == null ? 0 : total);
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<PointHistoryDto> rows = jdbc.query("""
				SELECT h.point_history_id, h.type, h.reason, h.memo, h.amount, h.balance_after, h.expires_at, o.order_no, h.created_at
				FROM point_history h LEFT JOIN orders o ON o.order_id = h.order_id
				WHERE h.member_id = :m
				ORDER BY h.created_at DESC, h.point_history_id DESC
				LIMIT :limit OFFSET :offset
				""", params, (rs, i) -> new PointHistoryDto(rs.getLong("point_history_id"), rs.getString("type"), rs.getString("reason"),
				rs.getString("memo"), rs.getInt("amount"), rs.getInt("balance_after"),
				rs.getTimestamp("expires_at") == null ? null : rs.getTimestamp("expires_at").toInstant(), rs.getString("order_no"),
				rs.getTimestamp("created_at").toInstant()));
		return slice.wrap(rows);
	}

	// ───────────────────────── 적립 ─────────────────────────

	/** PNT-003 가입 적립 */
	public void earnForSignup(Long memberId, String by) {
		earn(memberId, SIGNUP_POINT, "SIGNUP", null, null, "SIGNUP", by);
	}

	/** PNT-002 리뷰 적립: 주문 상품당 1회 (리뷰를 지웠다 다시 써도 다시 주지 않는다) */
	public void earnForReview(Long memberId, Long orderItemId, Long orderId, String by) {
		earn(memberId, REVIEW_POINT, "REVIEW", null, orderId, "REVIEW:" + orderItemId, by);
	}

	/** PNT-001 구매 적립 (BR-020: 구매 확정 시). 적립액을 주문에 기록한다 */
	public void earnForPurchase(Order order, String by) {
		int amount = purchaseEarn(order.getItemsAmount(), order.getCouponDiscount(), order.getPointUsed());
		if (amount > 0 && earn(order.getMember().getId(), amount, "PURCHASE", null, order.getId(), "PURCHASE:" + order.getId(), by)) {
			order.setPointEarned(amount);
		}
	}

	/** 적립. refKey 가 이미 있으면(같은 사유로 이미 적립) 적립하지 않고 false */
	boolean earn(Long memberId, int amount, String reason, String memo, Long orderId, String refKey, String by) {
		Instant now = Instant.now();
		int balance = lockBalance(memberId);
		if (refKey != null && exists("SELECT 1 FROM point_history WHERE member_id = :m AND ref_key = :k",
				new MapSqlParameterSource("m", memberId).addValue("k", refKey))) {
			return false;
		}
		balance = expireDue(memberId, now, by, balance);
		int after = balance + amount;
		Instant expiresAt = Rules.endOfDay(Rules.today().plusDays(VALID_DAYS)); // BR-022: 서울 기준 종료일 23:59:59
		insertHistory(memberId, "EARN", reason, memo, amount, after, amount, expiresAt, orderId, refKey, by, now);
		setBalance(memberId, after);
		return true;
	}

	// ───────────────────────── 주문 · 결제 연동 ─────────────────────────

	/** 주문 생성 시 검증 (BR-014 · 015). 사용 처리는 결제 성공 시 (BR-016) */
	public int validateForOrder(Long memberId, Integer pointToUse, int payableBeforePoint) {
		if (pointToUse == null || pointToUse == 0) {
			return 0;
		}
		if (pointToUse < 0 || pointToUse % USE_UNIT != 0) {
			throw pointError(HttpStatus.BAD_REQUEST, "POINT_INVALID_UNIT", "적립금은 100원 단위로 사용할 수 있습니다.");
		}
		int balance = expireDue(memberId, Instant.now(), "SYSTEM", lockBalance(memberId));
		if (balance < MIN_USABLE_BALANCE) {
			throw pointError(HttpStatus.BAD_REQUEST, "POINT_INVALID_UNIT", "보유 적립금이 1,000원 이상일 때 사용할 수 있습니다.");
		}
		if (pointToUse > payableBeforePoint - MIN_CARD_AMOUNT) {
			throw pointError(HttpStatus.BAD_REQUEST, "POINT_EXCEEDS_LIMIT",
					"카드 결제 금액이 1,000원 이상 남아야 합니다. (최대 " + String.format("%,d", maxUsable(balance, payableBeforePoint)) + "원 사용 가능)");
		}
		if (pointToUse > balance) {
			throw pointError(HttpStatus.CONFLICT, "POINT_INSUFFICIENT", "보유 적립금(" + String.format("%,d", balance) + "원)이 부족합니다.");
		}
		return pointToUse;
	}

	/** BR-017: 결제 트랜잭션 안에서 잔액을 다시 확인한다. 부족하면 false (카드 승인 전에 막는다) */
	public boolean checkForPayment(Order order) {
		if (order.getPointUsed() == 0) {
			return true;
		}
		Long memberId = order.getMember().getId();
		return expireDue(memberId, Instant.now(), "SYSTEM", lockBalance(memberId)) >= order.getPointUsed();
	}

	/** PNT-006: 결제 성공 트랜잭션에서 차감 (checkForPayment 로 잠금 · 확인을 마친 뒤 호출) */
	public void useForPayment(Order order, Instant at) {
		if (order.getPointUsed() == 0) {
			return;
		}
		deductFifo(order.getMember().getId(), order.getPointUsed(), "USE", "ORDER_USE", null, order.getId(), "SYSTEM", at);
	}

	/**
	 * PNT-007 · BR-019: 결제된 주문의 취소 · 환불 시 복구. 차감했던 적립분으로 되돌리고(BR-021) 원래 유효기간을 유지한다.
	 * 이미 유효기간이 지난 적립분은 복구 직후 소멸 처리한다.
	 */
	public void restoreForRefund(Order order, String by) {
		if (order.getPointUsed() == 0) {
			return;
		}
		Long memberId = order.getMember().getId();
		int balance = lockBalance(memberId);
		var params = new MapSqlParameterSource("o", order.getId()).addValue("m", memberId);
		if (exists("SELECT 1 FROM point_history WHERE order_id = :o AND member_id = :m AND type = 'RESTORE'", params)) {
			return; // 이미 복구함
		}
		List<long[]> usages = jdbc.query("""
				SELECT u.earn_history_id, u.amount FROM point_usage u
				JOIN point_history h ON h.point_history_id = u.use_history_id
				WHERE h.order_id = :o AND h.member_id = :m AND h.type = 'USE'
				""", params, (rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) });
		if (usages.isEmpty()) {
			return; // 결제 전에 취소된 주문: 쓴 적립금이 없다
		}
		int total = 0;
		for (long[] u : usages) {
			jdbc.update("UPDATE point_history SET remaining = remaining + :a WHERE point_history_id = :id",
					new MapSqlParameterSource("a", u[1]).addValue("id", u[0]));
			total += (int) u[1];
		}
		Instant now = Instant.now();
		int after = balance + total;
		insertHistory(memberId, "RESTORE", "ORDER_REFUND", null, total, after, null, null, order.getId(), null, by, now);
		setBalance(memberId, after);
		expireDue(memberId, now, "SYSTEM", after);
	}

	// ───────────────────────── 관리자 ─────────────────────────

	/** PNT-004: 관리자 지급(양수) · 회수(음수). 작업 로그(BR-032)를 남긴다 */
	public PointSummary adminAdjust(AuthMember admin, Long memberId, Integer amount, String rawMemo) {
		int before = balance(memberId);
		PointSummary after = adjust(admin.loginId(), memberId, amount, rawMemo);
		audit.record(admin, amount > 0 ? "POINT_GRANT" : "POINT_REVOKE", TargetType.POINT, memberId,
				(amount > 0 ? "적립금 지급 " : "적립금 회수 ") + String.format("%,d", Math.abs(amount)) + "원 — " + Rules.trim(rawMemo),
				Map.of("balance", before), Map.of("balance", after.balance(), "amount", amount));
		return after;
	}

	/** 지급(양수) · 회수(음수). 회수는 잔액까지만. 샘플 데이터 지급(by = SYSTEM)도 이 메서드를 쓴다 */
	public PointSummary adjust(String adminLoginId, Long memberId, Integer amount, String rawMemo) {
		String memo = Rules.trim(rawMemo);
		Rules.errors()
				.require(amount != null && amount != 0 && Math.abs(amount) <= MAX_ADMIN_AMOUNT, "amount",
						"지급 · 회수 금액은 1~1,000,000원입니다. (회수는 음수)")
				.require(!memo.isEmpty() && memo.length() <= 100, "memo", "사유를 1~100자로 입력해 주세요.")
				.throwIfAny();
		if (!exists("SELECT 1 FROM member WHERE member_id = :m AND role = 'USER'", new MapSqlParameterSource("m", memberId))) {
			throw ApiException.notFound("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다.");
		}
		if (amount > 0) {
			earn(memberId, amount, "ADMIN", memo, null, null, adminLoginId);
		} else {
			Instant now = Instant.now();
			int balance = expireDue(memberId, now, adminLoginId, lockBalance(memberId));
			if (-amount > balance) {
				throw pointError(HttpStatus.CONFLICT, "POINT_INSUFFICIENT", "회수 금액이 보유 적립금(" + String.format("%,d", balance) + "원)보다 큽니다.");
			}
			deductFifo(memberId, -amount, "REVOKE", "ADMIN", memo, null, adminLoginId, now);
		}
		return summary(memberId);
	}

	// ───────────────────────── 소멸 (PNT-008) ─────────────────────────

	/** 유효기간이 지난 적립분이 있는 회원 모두를 소멸 처리한다 (매일 배치). 처리한 회원 수 */
	public int expireAll(Instant now) {
		List<Long> members = jdbc.queryForList("""
				SELECT DISTINCT member_id FROM point_history WHERE type = 'EARN' AND remaining > 0 AND expires_at <= :now
				""", new MapSqlParameterSource("now", Timestamp.from(now)), Long.class);
		for (Long m : members) {
			lockBalance(m);
			expireDue(m, now, "SYSTEM");
		}
		return members.size();
	}

	private int expireDue(Long memberId, Instant now, String by) {
		return expireDue(memberId, now, by, balance(memberId));
	}

	/** 잠금을 잡은 상태에서 호출. 소멸 후 잔액 */
	private int expireDue(Long memberId, Instant now, String by, int balance) {
		List<long[]> due = jdbc.query("""
				SELECT point_history_id, remaining FROM point_history
				WHERE member_id = :m AND type = 'EARN' AND remaining > 0 AND expires_at <= :now
				ORDER BY expires_at, point_history_id
				""", new MapSqlParameterSource("m", memberId).addValue("now", Timestamp.from(now)),
				(rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) });
		for (long[] d : due) {
			int amount = (int) d[1];
			balance -= amount;
			jdbc.update("UPDATE point_history SET remaining = 0 WHERE point_history_id = :id", Map.of("id", d[0]));
			insertHistory(memberId, "EXPIRE", "EXPIRED", null, -amount, balance, null, null, null, null, by, now);
		}
		if (!due.isEmpty()) {
			setBalance(memberId, balance);
		}
		return balance;
	}

	// ───────────────────────── 내부 ─────────────────────────

	/** 유효기간이 빠른 적립분부터 차감 (BR-021). 잠금 · 잔액 확인을 마친 뒤 호출 */
	private void deductFifo(Long memberId, int amount, String type, String reason, String memo, Long orderId, String by, Instant now) {
		int balance = lockBalance(memberId);
		List<long[]> earns = jdbc.query("""
				SELECT point_history_id, remaining FROM point_history
				WHERE member_id = :m AND type = 'EARN' AND remaining > 0 AND expires_at > :now
				ORDER BY expires_at, point_history_id
				FOR UPDATE
				""", new MapSqlParameterSource("m", memberId).addValue("now", Timestamp.from(now)),
				(rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) });
		int after = balance - amount;
		long useId = insertHistory(memberId, type, reason, memo, -amount, after, null, null, orderId, null, by, now);
		int left = amount;
		for (long[] e : earns) {
			if (left == 0) {
				break;
			}
			int take = (int) Math.min(left, e[1]);
			jdbc.update("UPDATE point_history SET remaining = remaining - :t WHERE point_history_id = :id",
					new MapSqlParameterSource("t", take).addValue("id", e[0]));
			jdbc.update("INSERT INTO point_usage (use_history_id, earn_history_id, amount) VALUES (:u, :e, :a)",
					new MapSqlParameterSource("u", useId).addValue("e", e[0]).addValue("a", take));
			left -= take;
		}
		if (left > 0) {
			// 잔액과 원장이 어긋난 경우: 트랜잭션 전체를 되돌린다
			throw pointError(HttpStatus.CONFLICT, "POINT_INSUFFICIENT", "적립금 잔액이 부족합니다.");
		}
		setBalance(memberId, after);
	}

	private int lockBalance(Long memberId) {
		List<Integer> b = jdbc.queryForList("SELECT point_balance FROM member WHERE member_id = :m FOR UPDATE", Map.of("m", memberId), Integer.class);
		if (b.isEmpty()) {
			throw ApiException.notFound("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다.");
		}
		return b.get(0);
	}

	private void setBalance(Long memberId, int balance) {
		jdbc.update("UPDATE member SET point_balance = :b WHERE member_id = :m", new MapSqlParameterSource("b", balance).addValue("m", memberId));
	}

	private long insertHistory(Long memberId, String type, String reason, String memo, int amount, int balanceAfter, Integer remaining,
			Instant expiresAt, Long orderId, String refKey, String by, Instant at) {
		Long id = jdbc.queryForObject("""
				INSERT INTO point_history (member_id, type, reason, memo, amount, balance_after, remaining, expires_at, order_id, ref_key, created_by, created_at)
				VALUES (:m, :type, :reason, :memo, :amount, :after, :remaining, :expiresAt, :orderId, :refKey, :by, :at)
				RETURNING point_history_id
				""", new MapSqlParameterSource("m", memberId).addValue("type", type).addValue("reason", reason).addValue("memo", memo)
				.addValue("amount", amount).addValue("after", balanceAfter).addValue("remaining", remaining)
				.addValue("expiresAt", expiresAt == null ? null : Timestamp.from(expiresAt)).addValue("orderId", orderId)
				.addValue("refKey", refKey).addValue("by", by == null ? "SYSTEM" : by.length() > 20 ? by.substring(0, 20) : by)
				.addValue("at", Timestamp.from(at)), Long.class);
		return id == null ? 0 : id;
	}

	private boolean exists(String sql, MapSqlParameterSource params) {
		return !jdbc.queryForList(sql + " LIMIT 1", params).isEmpty();
	}

	private static ApiException pointError(HttpStatus status, String code, String message) {
		return new ApiException(status, code, message, List.of(new ApiException.FieldError("pointToUse", message)));
	}
}
