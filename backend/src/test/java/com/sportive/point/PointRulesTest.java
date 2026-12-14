package com.sportive.point;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** UT-005 적립금 한도 (BR-014 · BR-015) 와 구매 적립 1% (PNT-001) */
class PointRulesTest {

	@DisplayName("사용 한도: 보유 1,000원 이상, 카드 결제 1,000원 이상 남기고 100원 단위")
	@ParameterizedTest(name = "보유 {0}원, 결제 예정 {1}원 → 최대 {2}원")
	@CsvSource({ "999, 50000, 0", "1000, 50000, 1000", "10000, 50000, 10000", "10000, 8000, 7000", "10000, 1999, 900", "10000, 1000, 0",
			"10000, 500, 0", "5555, 50000, 5500" })
	void maxUsable(int balance, int payable, int max) {
		assertThat(PointService.maxUsable(balance, payable)).isEqualTo(max);
	}

	@DisplayName("구매 적립: (상품 합계 − 쿠폰 − 적립금 사용) × 1%, 원 단위 버림")
	@ParameterizedTest(name = "상품 {0} · 쿠폰 {1} · 적립금 {2} → {3}원")
	@CsvSource({ "50000, 0, 0, 500", "50000, 5000, 0, 450", "50000, 5000, 1000, 440", "199, 0, 0, 1", "99, 0, 0, 0", "1000, 2000, 0, 0" })
	void purchaseEarn(int items, int coupon, int point, int earn) {
		assertThat(PointService.purchaseEarn(items, coupon, point)).isEqualTo(earn);
	}
}
