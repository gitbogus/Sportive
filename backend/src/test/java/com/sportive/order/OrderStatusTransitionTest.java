package com.sportive.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** UT-002 주문 상태 전이표 전체 (기획서 2-5 + v1.2 4-5 클레임): 11 × 11 = 121 가지 조합 */
class OrderStatusTransitionTest {

	/** 관리자가 바꿀 수 있는 전이 — 기획서 표 그대로. 여기 없는 조합은 모두 거부 */
	private static final Map<OrderStatus, Set<OrderStatus>> EXPECTED = Map.of(
			OrderStatus.PAID, EnumSet.of(OrderStatus.PREPARING, OrderStatus.REFUNDED),
			OrderStatus.PREPARING, EnumSet.of(OrderStatus.SHIPPING, OrderStatus.REFUNDED),
			OrderStatus.SHIPPING, EnumSet.of(OrderStatus.DELIVERED));

	static Stream<Arguments> allPairs() {
		return Stream.of(OrderStatus.values()).flatMap(from -> Stream.of(OrderStatus.values()).map(to -> Arguments.of(from, to)));
	}

	@DisplayName("관리자 상태 변경 허용 여부")
	@ParameterizedTest(name = "{0} → {1}")
	@MethodSource("allPairs")
	void adminTransition(OrderStatus from, OrderStatus to) {
		boolean expected = EXPECTED.getOrDefault(from, Set.of()).contains(to);
		assertThat(from.adminCanChangeTo(to)).isEqualTo(expected);
	}

	/** 교환 · 반품 흐름 (v1.2 4-5) — 클레임 API 로만 바뀐다 */
	private static final Map<OrderStatus, Set<OrderStatus>> EXPECTED_CLAIM = Map.of(
			OrderStatus.DELIVERED, EnumSet.of(OrderStatus.CLAIM_REQUESTED),
			OrderStatus.CLAIM_REQUESTED, EnumSet.of(OrderStatus.DELIVERED, OrderStatus.RETURNING),
			OrderStatus.RETURNING, EnumSet.of(OrderStatus.REFUNDED, OrderStatus.PREPARING));

	@DisplayName("클레임 상태 전이 허용 여부")
	@ParameterizedTest(name = "{0} → {1}")
	@MethodSource("allPairs")
	void claimTransition(OrderStatus from, OrderStatus to) {
		boolean expected = EXPECTED_CLAIM.getOrDefault(from, Set.of()).contains(to);
		assertThat(from.claimCanChangeTo(to)).isEqualTo(expected);
	}

	@ParameterizedTest(name = "클레임 상태 {0} 는 관리자 상태 변경(단건 · 일괄)으로 바꿀 수 없다")
	@MethodSource("claimStates")
	void claimStatesNotAdminChangeable(OrderStatus s) {
		assertThat(EnumSet.allOf(OrderStatus.class)).noneMatch(s::adminCanChangeTo);
		assertThat(EnumSet.allOf(OrderStatus.class)).noneMatch(to -> to.adminCanChangeTo(s));
	}

	static Stream<OrderStatus> claimStates() {
		return Stream.of(OrderStatus.CLAIM_REQUESTED, OrderStatus.RETURNING);
	}

	@ParameterizedTest(name = "종료 상태 {0} 에서는 어떤 상태로도 바꿀 수 없다")
	@MethodSource("terminal")
	void terminalStates(OrderStatus s) {
		assertThat(EnumSet.allOf(OrderStatus.class)).noneMatch(s::adminCanChangeTo);
	}

	static Stream<OrderStatus> terminal() {
		return Stream.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED, OrderStatus.REFUNDED, OrderStatus.DELIVERED);
	}

	@ParameterizedTest(name = "진행 중 주문(탈퇴 불가): {0}")
	@MethodSource("allStatuses")
	void activeStatuses(OrderStatus s) {
		boolean active = s == OrderStatus.ORDERED || s == OrderStatus.PAID || s == OrderStatus.PREPARING || s == OrderStatus.SHIPPING
				|| s == OrderStatus.CLAIM_REQUESTED || s == OrderStatus.RETURNING;
		assertThat(OrderStatus.ACTIVE_STATUSES.contains(s)).isEqualTo(active);
	}

	static Stream<OrderStatus> allStatuses() {
		return Stream.of(OrderStatus.values());
	}
}
