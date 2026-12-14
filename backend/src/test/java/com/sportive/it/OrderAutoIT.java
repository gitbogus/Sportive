package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.order.OrderAutoService;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.PaymentService;
import com.sportive.security.AuthMember;
import com.sportive.support.IntegrationTestSupport;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** ORD-007 · ORD-008 자동 처리 (BR-027): 고정 시계로 경계 시각을 만들어 실제 DB 에서 확인 */
class OrderAutoIT extends IntegrationTestSupport {

	@Autowired
	OrderAutoService orderAutoService;

	@Autowired
	PaymentService paymentService;

	private int history(String orderNo, String to, String by) {
		return data.count("""
				SELECT count(*) FROM order_status_history h JOIN orders o ON o.order_id = h.order_id
				WHERE o.order_no = :no AND h.to_status = :to AND h.changed_by = :by
				""", Map.of("no", orderNo, "to", to, "by", by));
	}

	@Test
	@DisplayName("미결제 자동 취소: 29분 59초는 유지, 30분이 되면 CANCELLED (처리 주체 SYSTEM), 결제된 주문은 그대로")
	void cancelUnpaid() {
		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		clock.set(now);
		long optionId = data.option(10_000, 10);
		AuthMember m = data.member();
		OrderDto keep = data.order(m, optionId);
		OrderDto cancel = data.order(m, optionId);
		OrderDto paid = data.order(m, optionId);
		paymentService.pay(m, paid.orderNo(), "1111", "it-auto-" + paid.orderNo());
		data.orderedAt(keep.orderNo(), now.minus(Duration.ofMinutes(30)).plusSeconds(1));
		data.orderedAt(cancel.orderNo(), now.minus(Duration.ofMinutes(30)));
		data.orderedAt(paid.orderNo(), now.minus(Duration.ofHours(1)));

		orderAutoService.cancelUnpaid();

		assertThat(data.status(keep.orderNo())).isEqualTo("ORDERED");
		assertThat(data.status(cancel.orderNo())).isEqualTo("CANCELLED");
		assertThat(data.status(paid.orderNo())).isEqualTo("PAID");
		assertThat(history(cancel.orderNo(), "CANCELLED", "SYSTEM")).isEqualTo(1);
		assertThat(data.stock(optionId)).isEqualTo(9); // 결제 전 주문 취소는 재고를 건드리지 않는다

		// 1초 뒤 다시 돌면 남은 주문도 취소, 이미 취소된 주문은 다시 처리하지 않는다
		clock.advance(Duration.ofSeconds(1));
		orderAutoService.cancelUnpaid();
		assertThat(data.status(keep.orderNo())).isEqualTo("CANCELLED");
		assertThat(history(cancel.orderNo(), "CANCELLED", "SYSTEM")).isEqualTo(1);
	}

	@Test
	@DisplayName("결제 실패(PAYMENT_FAILED) 주문도 30분이 지나면 취소")
	void cancelPaymentFailed() {
		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		clock.set(now);
		AuthMember m = data.member();
		OrderDto o = data.order(m, data.option(10_000, 10));
		try {
			paymentService.pay(m, o.orderNo(), "2222", "it-fail-" + o.orderNo()); // 승인 거절
		} catch (RuntimeException expected) {
			// CARD_DECLINED
		}
		assertThat(data.status(o.orderNo())).isEqualTo("PAYMENT_FAILED");
		data.orderedAt(o.orderNo(), now.minus(Duration.ofMinutes(31)));
		orderAutoService.cancelUnpaid();
		assertThat(data.status(o.orderNo())).isEqualTo("CANCELLED");
	}

	@Test
	@DisplayName("자동 구매 확정: 배송 완료 후 6일 23시간 59분은 유지, 7일이 되면 CONFIRMED + 1% 적립 (한 번만)")
	void confirmDelivered() {
		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		clock.set(now);
		long optionId = data.option(50_000, 10);
		AuthMember m = data.member();
		OrderDto keep = data.order(m, optionId);
		OrderDto confirm = data.order(m, optionId);
		data.delivered(keep.orderNo(), now.minus(Duration.ofDays(7)).plus(Duration.ofMinutes(1)));
		data.delivered(confirm.orderNo(), now.minus(Duration.ofDays(7)));

		orderAutoService.confirmDelivered();

		assertThat(data.status(keep.orderNo())).isEqualTo("DELIVERED");
		assertThat(data.status(confirm.orderNo())).isEqualTo("CONFIRMED");
		assertThat(history(confirm.orderNo(), "CONFIRMED", "SYSTEM")).isEqualTo(1);
		Map<String, Object> point = data.jdbc().queryForMap("SELECT point_earned FROM orders WHERE order_no = :no", Map.of("no", confirm.orderNo()));
		assertThat(point.get("point_earned")).isEqualTo(500); // 상품 50,000원 × 1%

		clock.advance(Duration.ofMinutes(1));
		orderAutoService.confirmDelivered();
		assertThat(data.status(keep.orderNo())).isEqualTo("CONFIRMED");
		assertThat(data.count("SELECT count(*) FROM point_history WHERE ref_key = :k",
				Map.of("k", "PURCHASE:" + confirm.orderId()))).isEqualTo(1);
	}
}
