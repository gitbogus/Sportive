package com.sportive.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.member.Member;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** UT-001 주문 금액은 서버가 계산 (PAY-007): 배송비는 할인 전 상품 합계 기준 (BR-013) */
class OrderAmountsTest {

	private static final Instant AT = Instant.parse("2026-12-14T01:00:00Z"); // 서울 10:00

	private static Order order(int... lineAmounts) {
		Member m = new Member("user1", "x", "테스트", "u@test", "010-1234-5678", Member.Role.USER);
		Order o = new Order(7L, m, "김철수", "010-1234-5678", "(06236) 서울", false, AT);
		for (int amount : lineAmounts) {
			o.addItem(new OrderItem(1L, 1L, "상품", "블랙 / 260", amount, 1));
		}
		o.calculateAmounts();
		return o;
	}

	@Test
	@DisplayName("주문번호는 ORD-서울날짜-일련번호 6자리")
	void orderNo() {
		assertThat(order(1000).getOrderNo()).isEqualTo("ORD-20261214-000007");
	}

	@Test
	void underThreshold() {
		Order o = order(30_000, 19_999);
		assertThat(o.getItemsAmount()).isEqualTo(49_999);
		assertThat(o.getShippingFee()).isEqualTo(3_000);
		assertThat(o.getTotalAmount()).isEqualTo(52_999);
	}

	@Test
	@DisplayName("쿠폰으로 5만 원 아래가 돼도 무료 배송 유지 (할인 전 금액 기준)")
	void couponDoesNotChangeShipping() {
		Order o = order(50_000);
		o.applyCoupon(1L, "5천원 쿠폰", 5_000);
		assertThat(o.getShippingFee()).isZero();
		assertThat(o.getTotalAmount()).isEqualTo(45_000);
	}

	@Test
	void couponAndPoint() {
		Order o = order(40_000);
		o.applyCoupon(1L, "쿠폰", 4_000);
		o.applyPoint(2_000);
		assertThat(o.getTotalAmount()).isEqualTo(40_000 + 3_000 - 4_000 - 2_000);
	}

	@Test
	@DisplayName("상태 변경은 이력에 남는다 (처음 이력은 접수)")
	void history() {
		Order o = order(1000);
		o.changeStatus(OrderStatus.CANCELLED, "SYSTEM", AT.plusSeconds(1800));
		assertThat(o.getHistory()).extracting(OrderStatusHistory::getToStatus).containsExactly(OrderStatus.ORDERED, OrderStatus.CANCELLED);
		assertThat(o.getHistory().get(1).getChangedBy()).isEqualTo("SYSTEM");
	}
}
