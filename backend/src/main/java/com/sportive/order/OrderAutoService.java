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
				       WHERE h.order_id = o.order_id AND h.to_status = 'DELIVERED') <= :cutoff
				ORDER BY o.order_id
				LIMIT :limit
				""", Map.of("cutoff", Timestamp.from(now.minus(CONFIRM_AFTER)), "limit", BATCH_SIZE), String.class);
		int done = 0;
		for (String orderNo : orderNos) {
			Boolean changed = tx.execute(s -> orderRepository.lockByOrderNo(orderNo).filter(o -> confirmDue(o.getStatus(), deliveredAt(o), now))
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

	private Instant deliveredAt(Order o) {
		return o.getHistory().stream().filter(h -> h.getToStatus() == OrderStatus.DELIVERED).map(OrderStatusHistory::getChangedAt)
				.max(Instant::compareTo).orElse(null);
	}
}
