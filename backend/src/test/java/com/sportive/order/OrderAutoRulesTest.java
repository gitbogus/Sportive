package com.sportive.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** UT-006 스케줄러 시간 경계 (BR-027): 29분 59초 유지 / 30분 취소, 6일 23시간 59분 유지 / 7일 확정 */
class OrderAutoRulesTest {

	private static final Instant T0 = Instant.parse("2026-12-14T00:00:00Z");

	@DisplayName("미결제 자동 취소 경계")
	@ParameterizedTest(name = "접수 후 {0}초 → 취소 대상={1}")
	@CsvSource({ "0, false", "1799, false", "1800, true", "1801, true", "86400, true" })
	void unpaidBoundary(long seconds, boolean expired) {
		assertThat(OrderAutoService.unpaidExpired(OrderStatus.ORDERED, T0, T0.plusSeconds(seconds))).isEqualTo(expired);
		assertThat(OrderAutoService.unpaidExpired(OrderStatus.PAYMENT_FAILED, T0, T0.plusSeconds(seconds))).isEqualTo(expired);
	}

	@ParameterizedTest(name = "{0} 상태는 30분이 지나도 자동 취소하지 않는다")
	@EnumSource(value = OrderStatus.class, names = { "ORDERED", "PAYMENT_FAILED" }, mode = EnumSource.Mode.EXCLUDE)
	void onlyUnpaidCancelled(OrderStatus status) {
		assertThat(OrderAutoService.unpaidExpired(status, T0, T0.plus(Duration.ofDays(1)))).isFalse();
	}

	@DisplayName("자동 구매 확정 경계")
	@ParameterizedTest(name = "배송 완료 후 {0}분 → 확정 대상={1}")
	@CsvSource({ "0, false", "10079, false", "10080, true", "20000, true" })
	void confirmBoundary(long minutes, boolean due) {
		assertThat(OrderAutoService.confirmDue(OrderStatus.DELIVERED, T0, T0.plus(Duration.ofMinutes(minutes)))).isEqualTo(due);
	}

	@ParameterizedTest(name = "{0} 상태는 자동 구매 확정하지 않는다")
	@EnumSource(value = OrderStatus.class, names = "DELIVERED", mode = EnumSource.Mode.EXCLUDE)
	void onlyDeliveredConfirmed(OrderStatus status) {
		assertThat(OrderAutoService.confirmDue(status, T0, T0.plus(Duration.ofDays(30)))).isFalse();
	}

	@org.junit.jupiter.api.Test
	void deliveredAtUnknown() {
		assertThat(OrderAutoService.confirmDue(OrderStatus.DELIVERED, null, T0)).isFalse();
	}
}
