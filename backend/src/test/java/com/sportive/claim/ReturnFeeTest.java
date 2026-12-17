package com.sportive.claim;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.claim.ClaimDtos.Reason;
import com.sportive.claim.ClaimDtos.Type;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR-030 반품 배송비: 단순 변심 · 사이즈 반품만 3,000원 (결제 금액을 넘지 않게), 불량 · 오배송 · 교환은 0원 */
class ReturnFeeTest {

	@ParameterizedTest(name = "{0} · {1} · 결제 {2}원 → {3}원")
	@CsvSource({
			"RETURN, CHANGE_OF_MIND, 50000, 3000",
			"RETURN, SIZE, 50000, 3000",
			"RETURN, DEFECT, 50000, 0",
			"RETURN, WRONG_ITEM, 50000, 0",
			"EXCHANGE, CHANGE_OF_MIND, 50000, 0",
			"EXCHANGE, SIZE, 50000, 0",
			"RETURN, SIZE, 3000, 3000",
			"RETURN, SIZE, 2999, 2999",
			"RETURN, SIZE, 0, 0" })
	void returnFee(Type type, Reason reason, int total, int expected) {
		assertThat(ClaimService.returnFee(type, reason, total)).isEqualTo(expected);
	}
}
