package com.sportive.order;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** 2-5 주문 상태 (+ 고도화 v1.2 4-5 클레임 상태) */
public enum OrderStatus {
	ORDERED, PAID, PAYMENT_FAILED, PREPARING, SHIPPING, DELIVERED, CLAIM_REQUESTED, RETURNING, CONFIRMED, CANCELLED, REFUNDED;

	/** 관리자가 주문 관리 화면에서 바꿀 수 있는 전이 (단건 · 일괄 변경) */
	public static final Map<OrderStatus, Set<OrderStatus>> ADMIN_TRANSITIONS = Map.of(
			PAID, EnumSet.of(PREPARING, REFUNDED),
			PREPARING, EnumSet.of(SHIPPING, REFUNDED),
			SHIPPING, EnumSet.of(DELIVERED));

	/**
	 * 교환 · 반품 흐름의 전이 (기획서 v1.2 4-5). 주문 상태 변경 API 로는 할 수 없고 클레임 API 로만 바뀐다.
	 * DELIVERED → CLAIM_REQUESTED(회원 신청) → DELIVERED(거절) | RETURNING(승인) → REFUNDED(반품 회수 완료) | PREPARING(교환 회수 완료)
	 */
	public static final Map<OrderStatus, Set<OrderStatus>> CLAIM_TRANSITIONS = Map.of(
			DELIVERED, EnumSet.of(CLAIM_REQUESTED),
			CLAIM_REQUESTED, EnumSet.of(DELIVERED, RETURNING),
			RETURNING, EnumSet.of(REFUNDED, PREPARING));

	/** 결제가 성공한 적이 있는(매출 집계 대상) 상태 */
	public static final Set<OrderStatus> PAID_STATUSES = EnumSet.of(PAID, PREPARING, SHIPPING, DELIVERED, CLAIM_REQUESTED, RETURNING, CONFIRMED,
			REFUNDED);

	/** 진행 중 주문 — 회원 탈퇴 불가 조건 (MEM-007). 클레임 처리 중인 주문도 포함 */
	public static final Set<OrderStatus> ACTIVE_STATUSES = EnumSet.of(ORDERED, PAID, PREPARING, SHIPPING, CLAIM_REQUESTED, RETURNING);

	public boolean adminCanChangeTo(OrderStatus to) {
		return ADMIN_TRANSITIONS.getOrDefault(this, Set.of()).contains(to);
	}

	public boolean claimCanChangeTo(OrderStatus to) {
		return CLAIM_TRANSITIONS.getOrDefault(this, Set.of()).contains(to);
	}
}
