package com.sportive.order;

import com.sportive.point.PointService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 주문 자동 처리 (BR-027). 처리 주체는 SYSTEM 으로 상태 이력에 남긴다.
 * - ORD-008 미결제 자동 취소: 접수 후 30분이 지난 ORDERED · PAYMENT_FAILED 주문을 CANCELLED (재고 · 쿠폰 · 적립금은 결제 전이라 되돌릴 것이 없다)
 * - ORD-007 자동 구매 확정: 배송 완료(DELIVERED) 후 7일이 지난 주문을 CONFIRMED + 구매 적립(PNT-001)
 * 주문마다 별도 트랜잭션으로 행을 잠그고 상태를 다시 확인한다 — 그 사이 회원이 결제 · 구매 확정했으면 건너뛴다.
 * 시간은 주입한 Clock 으로 정해 테스트에서 경계(29분 59초 / 30분, 6일 23시간 59분 / 7일)를 검증한다.
 */
@Service
public class OrderAutoService {

	public static final Duration UNPAID_LIMIT = Duration.ofMinutes(30);
	public static final Duration CONFIRM_AFTER = Duration.ofDays(7);
	public static final int BATCH_SIZE = 500;
	static final String SYSTEM = "SYSTEM";

	private final NamedParameterJdbcTemplate jdbc;
	private final OrderRepository orderRepository;
	private final PointService pointService;
	private final TransactionTemplate tx;
	private final Clock clock;

	public OrderAutoService(NamedParameterJdbcTemplate jdbc, OrderRepository orderRepository, PointService pointService,
			PlatformTransactionManager txManager, Clock clock) {
		this.jdbc = jdbc;
		this.orderRepository = orderRepository;
		this.pointService = pointService;
		this.tx = new TransactionTemplate(txManager);
		this.clock = clock;
	}

	/** 미결제 상태로 30분이 지났는가 (정확히 30분이면 취소 대상) */
	public static boolean unpaidExpired(OrderStatus status, Instant orderedAt, Instant now) {
		return (status == OrderStatus.ORDERED || status == OrderStatus.PAYMENT_FAILED) && !orderedAt.plus(UNPAID_LIMIT).isAfter(now);
	}

	/** 배송 완료 후 7일이 지났는가 (정확히 7일이면 확정 대상) */
	public static boolean confirmDue(OrderStatus status, Instant deliveredAt, Instant now) {
		return status == OrderStatus.DELIVERED && deliveredAt != null && !deliveredAt.plus(CONFIRM_AFTER).isAfter(now);
	}

	/**
	 * 배송 완료 후 지난 시간 (BR-027 · BR-030). 마지막 배송 완료(SHIPPING → DELIVERED)부터 세고,
	 * 교환 · 반품 신청으로 DELIVERED 가 아니던 기간은 뺀다 — 신청이 거절되면 남은 기간부터 다시 센다.
	 * 교환 후 다시 배송 완료되면 그때부터 새로 센다. 배송 완료된 적이 없으면 null.
	 * history 는 발생 순서(id 오름차순)여야 한다.
	 */
	public static Duration deliveredElapsed(List<OrderStatusHistory> history, Instant now) {
		int start = -1;
		for (int i = 0; i < history.size(); i++) {
			OrderStatusHistory h = history.get(i);
			if (h.getFromStatus() == OrderStatus.SHIPPING && h.getToStatus() == OrderStatus.DELIVERED) {
				start = i;
			}
		}
		if (start < 0) {
			return null;
		}
		Duration elapsed = Duration.ZERO;
		Instant since = null;
		for (int i = start; i < history.size(); i++) {
			OrderStatusHistory h = history.get(i);
			if (h.getToStatus() == OrderStatus.DELIVERED && since == null) {
				since = h.getChangedAt();
			} else if (h.getFromStatus() == OrderStatus.DELIVERED && since != null) {
				elapsed = elapsed.plus(Duration.between(since, h.getChangedAt()));
				since = null;
			}
		}
		if (since != null && now.isAfter(since)) {
			elapsed = elapsed.plus(Duration.between(since, now));
		}
		return elapsed;
	}

	/** 자동 구매 확정 대상인가: DELIVERED 상태로 (클레임 기간을 뺀) 7일이 지났다 */
	public static boolean confirmDue(Order o, Instant now) {
		Duration elapsed = deliveredElapsed(o.getHistory(), now);
		return o.getStatus() == OrderStatus.DELIVERED && elapsed != null && elapsed.compareTo(CONFIRM_AFTER) >= 0;
	}

	/** 교환 · 반품을 신청할 수 있는 기간 안인가 (BR-030: 배송 완료 후 7일 이내, 확정 전) */
	public static boolean claimWindowOpen(Order o, Instant now) {
		Duration elapsed = deliveredElapsed(o.getHistory(), now);
		return o.getStatus() == OrderStatus.DELIVERED && elapsed != null && elapsed.compareTo(CONFIRM_AFTER) < 0;
	}

	/** 교환 · 반품 신청 마감 시각 (지금 기준 남은 기간). 신청할 수 없으면 null */
	public static Instant claimDeadline(Order o, Instant now) {
		return claimWindowOpen(o, now) ? now.plus(CONFIRM_AFTER.minus(deliveredElapsed(o.getHistory(), now))) : null;
	}

	/** ORD-008: 처리한 주문 수 */
	public int cancelUnpaid() {
		Instant now = clock.instant();
		List<String> orderNos = jdbc.queryForList("""
				SELECT order_no FROM orders
				WHERE status IN ('ORDERED', 'PAYMENT_FAILED') AND ordered_at <= :cutoff
				ORDER BY ordered_at, order_id
				LIMIT :limit
				""", Map.of("cutoff", Timestamp.from(now.minus(UNPAID_LIMIT)), "limit", BATCH_SIZE), String.class);
		int done = 0;
		for (String orderNo : orderNos) {
			Boolean changed = tx.execute(s -> orderRepository.lockByOrderNo(orderNo)
					.filter(o -> unpaidExpired(o.getStatus(), o.getOrderedAt(), now))
					.map(o -> {
						o.changeStatus(OrderStatus.CANCELLED, SYSTEM, now);
						return true;
					}).orElse(false));
			if (Boolean.TRUE.equals(changed)) {
				done++;
			}
		}
		return done;
	}

	/** ORD-007: 처리한 주문 수 */
	public int confirmDelivered() {
		Instant now = clock.instant();
		List<String> orderNos = jdbc.queryForList("""
				SELECT o.order_no FROM orders o
				WHERE o.status = 'DELIVERED'
				  AND (SELECT max(h.changed_at) FROM order_status_history h
				       WHERE h.order_id = o.order_id AND h.from_status = 'SHIPPING' AND h.to_status = 'DELIVERED') <= :cutoff
				ORDER BY o.order_id
				LIMIT :limit
				""", Map.of("cutoff", Timestamp.from(now.minus(CONFIRM_AFTER)), "limit", BATCH_SIZE), String.class);
		int done = 0;
		for (String orderNo : orderNos) {
			// 후보는 마지막 배송 완료 시각으로 고르고, 클레임 기간을 뺀 경과 시간은 잠근 뒤 다시 계산한다
			Boolean changed = tx.execute(s -> orderRepository.lockByOrderNo(orderNo).filter(o -> confirmDue(o, now))
					.map(o -> {
						o.changeStatus(OrderStatus.CONFIRMED, SYSTEM, now);
						pointService.earnForPurchase(o, SYSTEM); // 회원이 직접 확정할 때와 같은 1% 적립 (중복 적립 없음)
						return true;
					}).orElse(false));
			if (Boolean.TRUE.equals(changed)) {
				done++;
			}
		}
		return done;
	}
}
