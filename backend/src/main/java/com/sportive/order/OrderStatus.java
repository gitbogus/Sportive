package com.sportive.order;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** 2-5 주문 상태 */
public enum OrderStatus {
	ORDERED, PAID, PAYMENT_FAILED, PREPARING, SHIPPING, DELIVERED, CONFIRMED, CANCELLED, REFUNDED;

	/** 관리자가 바꿀 수 있는 전이 */
	public static final Map<OrderStatus, Set<OrderStatus>> ADMIN_TRANSITIONS = Map.of(
			PAID, EnumSet.of(PREPARING, REFUNDED),
			PREPARING, EnumSet.of(SHIPPING, REFUNDED),
			SHIPPING, EnumSet.of(DELIVERED));

	/** 결제가 성공한 적이 있는(매출 집계 대상) 상태 */
	public static final Set<OrderStatus> PAID_STATUSES = EnumSet.of(PAID, PREPARING, SHIPPING, DELIVERED, CONFIRMED, REFUNDED);

	/** 진행 중 주문 — 회원 탈퇴 불가 조건 (MEM-007) */
	public static final Set<OrderStatus> ACTIVE_STATUSES = EnumSet.of(ORDERED, PAID, PREPARING, SHIPPING);

	public boolean adminCanChangeTo(OrderStatus to) {
		return ADMIN_TRANSITIONS.getOrDefault(this, Set.of()).contains(to);
	}
}
