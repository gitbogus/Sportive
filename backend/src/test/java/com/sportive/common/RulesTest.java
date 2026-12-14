package com.sportive.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** UT-001 배송비 경계값 · UT-004 입력 검증 규칙 (BR-005 · BR-024 · BR-025) */
class RulesTest {

	@DisplayName("배송비: 5만 원 이상 무료, 미만 3,000원, 상품이 없으면 0")
	@ParameterizedTest(name = "상품 합계 {0}원 → 배송비 {1}원")
	@CsvSource({ "0, 0", "-1, 0", "1, 3000", "49999, 3000", "50000, 0", "50001, 0", "1000000, 0" })
	void shippingFee(int itemsAmount, int fee) {
		assertThat(Rules.shippingFee(itemsAmount)).isEqualTo(fee);
	}

	@DisplayName("아이디: 영문 소문자 · 숫자 4~20자")
	@ParameterizedTest(name = "[{0}] 허용={1}")
	@CsvSource({ "user, true", "user1234, true", "abcdefghij0123456789, true", "usr, false", "abcdefghij01234567890, false", "User1, false",
			"user_1, false", "유저1234, false" })
	void loginId(String v, boolean ok) {
		assertThat(Rules.loginId(v) == null).isEqualTo(ok);
	}

	@DisplayName("비밀번호: 8~20자, 영문 · 숫자 · 특수문자 각 1개 이상")
	@ParameterizedTest(name = "[{0}] 허용={1}")
	@CsvSource({ "Test1234!, true", "a1!aaaaa, true", "a1!aaaa, false", "Abcdefgh1!Abcdefgh12, true", "Abcdefgh1!Abcdefgh123, false",
			"Test12345, false", "Testtest!, false", "12345678!, false" })
	void password(String v, boolean ok) {
		assertThat(Rules.password(v) == null).isEqualTo(ok);
	}

	@DisplayName("받는 분: 완성형 한글 2~20자 (BR-024)")
	@ParameterizedTest(name = "[{0}] 허용={1}")
	@CsvSource({ "김철수, true", "이준, true", "남궁가나다라마바사아자차카타파하가나다라, true", "김, false", "Kim, false", "김철수1, false", "김 철수, false",
			"ㄱㄴㄷ, false", "남궁가나다라마바사아자차카타파하가나다라마, false" })
	void koreanName(String v, boolean ok) {
		assertThat(Rules.koreanName(v) == null).isEqualTo(ok);
	}

	@DisplayName("연락처: 010-0000-0000 형식만 (BR-025)")
	@ParameterizedTest(name = "[{0}] 허용={1}")
	@CsvSource({ "010-1234-5678, true", "01012345678, false", "011-1234-5678, false", "010-123-5678, false", "010-1234-56789, false" })
	void phone(String v, boolean ok) {
		assertThat(Rules.phone(v) == null).isEqualTo(ok);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "1234", "123456", "abcde" })
	void zipcodeInvalid(String v) {
		assertThat(Rules.zipcode(v)).isNotNull();
	}

	@Test
	void zipcodeValid() {
		assertThat(Rules.zipcode("06236")).isNull();
	}

	@Test
	@DisplayName("검색어의 LIKE 와일드카드(%, _, \\)는 문자 그대로 검색되도록 이스케이프")
	void likePattern() {
		assertThat(Rules.likePattern("50%_Off\\")).isEqualTo("%50\\%\\_off\\\\%");
	}

	@Test
	@DisplayName("필드 오류는 모아서 VALIDATION_ERROR 한 번으로 던진다")
	void errorsCollect() {
		assertThatThrownBy(() -> Rules.errors().check("phone", Rules.phone("x")).check("zipcode", Rules.zipcode("1")).check("ok", null).throwIfAny())
				.isInstanceOfSatisfying(ApiException.class, e -> {
					assertThat(e.getCode()).isEqualTo("VALIDATION_ERROR");
					assertThat(e.getErrors()).extracting(ApiException.FieldError::field).containsExactly("phone", "zipcode");
				});
	}
}
