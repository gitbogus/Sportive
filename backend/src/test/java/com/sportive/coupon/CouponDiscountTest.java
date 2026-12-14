package com.sportive.coupon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** UT-003 쿠폰 할인 계산 (BR-011): 정액 · 정률(원 단위 버림) · 최대 할인 · 상품 합계 초과 금지 */
class CouponDiscountTest {

	private static Coupon coupon(Coupon.DiscountType type, int value, Integer max) {
		return new Coupon("테스트", null, type, value, max, 0, LocalDate.now(), LocalDate.now().plusDays(30), null, Coupon.IssueType.ADMIN, null, "test");
	}

	@DisplayName("정액 할인")
	@ParameterizedTest(name = "5,000원 쿠폰, 상품 {0}원 → {1}원 할인")
	@CsvSource({ "50000, 5000", "5000, 5000", "3000, 3000", "0, 0" })
	void fixed(int items, int discount) {
		assertThat(coupon(Coupon.DiscountType.FIXED, 5_000, null).discountFor(items)).isEqualTo(discount);
	}

	@DisplayName("정률 할인 (최대 할인 없음)")
	@ParameterizedTest(name = "10%, 상품 {0}원 → {1}원 할인")
	@CsvSource({ "50000, 5000", "12345, 1234", "9, 0", "0, 0" })
	void percent(int items, int discount) {
		assertThat(coupon(Coupon.DiscountType.PERCENT, 10, null).discountFor(items)).isEqualTo(discount);
	}

	@DisplayName("정률 할인 + 최대 할인 금액")
	@ParameterizedTest(name = "20% 최대 10,000원, 상품 {0}원 → {1}원 할인")
	@CsvSource({ "40000, 8000", "50000, 10000", "50001, 10000", "1000000, 10000" })
	void percentWithMax(int items, int discount) {
		assertThat(coupon(Coupon.DiscountType.PERCENT, 20, 10_000).discountFor(items)).isEqualTo(discount);
	}
}
