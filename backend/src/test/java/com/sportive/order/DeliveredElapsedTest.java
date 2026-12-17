package com.sportive.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** BR-027 · BR-030: 배송 완료 후 경과 시간 — 클레임 처리 기간은 빼고, 교환 후 재배송이면 새로 센다 */
class DeliveredElapsedTest {

	private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");

	private final List<OrderStatusHistory> history = new ArrayList<>();
	private OrderStatus current = OrderStatus.ORDERED;

	private DeliveredElapsedTest to(OrderStatus next, Duration afterT) {
		history.add(new OrderStatusHistory(null, current, next, "it", T.plus(afterT)));
		current = next;
		return this;
	}

	private Duration elapsedAt(Duration afterT) {
		return OrderAutoService.deliveredElapsed(history, T.plus(afterT));
	}

	private DeliveredElapsedTest shipped() {
		return to(OrderStatus.PAID, Duration.ZERO).to(OrderStatus.PREPARING, Duration.ZERO).to(OrderStatus.SHIPPING, Duration.ZERO);
	}

	@Test
	@DisplayName("배송 완료된 적이 없으면 null")
	void notDelivered() {
		shipped();
		assertThat(elapsedAt(Duration.ofDays(30))).isNull();
	}

	@Test
	@DisplayName("배송 완료 시각부터 지금까지")
	void simple() {
		shipped().to(OrderStatus.DELIVERED, Duration.ofDays(1));
		assertThat(elapsedAt(Duration.ofDays(8))).isEqualTo(Duration.ofDays(7));
		assertThat(elapsedAt(Duration.ofDays(1))).isZero();
	}

	@Test
	@DisplayName("클레임 신청 ~ 거절 기간은 세지 않는다 (3일 경과 → 신청 2일 → 거절 후 4일 = 7일)")
	void claimPeriodExcluded() {
		shipped().to(OrderStatus.DELIVERED, Duration.ofDays(0))
				.to(OrderStatus.CLAIM_REQUESTED, Duration.ofDays(3))
				.to(OrderStatus.DELIVERED, Duration.ofDays(5));
		assertThat(elapsedAt(Duration.ofDays(9).minusSeconds(1))).isEqualTo(Duration.ofDays(7).minusSeconds(1));
		assertThat(elapsedAt(Duration.ofDays(9))).isEqualTo(Duration.ofDays(7));
	}

	@Test
	@DisplayName("신청 중(CLAIM_REQUESTED)에는 시간이 멈춘다")
	void pausedWhileRequested() {
		shipped().to(OrderStatus.DELIVERED, Duration.ZERO).to(OrderStatus.CLAIM_REQUESTED, Duration.ofDays(2));
		assertThat(elapsedAt(Duration.ofDays(30))).isEqualTo(Duration.ofDays(2));
	}

	@Test
	@DisplayName("교환으로 다시 배송 완료되면 그 시각부터 새로 센다")
	void exchangeRestarts() {
		shipped().to(OrderStatus.DELIVERED, Duration.ZERO)
				.to(OrderStatus.CLAIM_REQUESTED, Duration.ofDays(5))
				.to(OrderStatus.RETURNING, Duration.ofDays(6))
				.to(OrderStatus.PREPARING, Duration.ofDays(8))
				.to(OrderStatus.SHIPPING, Duration.ofDays(9))
				.to(OrderStatus.DELIVERED, Duration.ofDays(10));
		assertThat(elapsedAt(Duration.ofDays(11))).isEqualTo(Duration.ofDays(1));
	}
}
