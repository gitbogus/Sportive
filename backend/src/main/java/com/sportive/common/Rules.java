package com.sportive.common;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 업무 규칙(2-13)과 입력 검증 규칙(2-2). 프론트엔드 utils/rules.ts 와 같은 기준. */
public final class Rules {

	private Rules() {
	}

	public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	public static final int FREE_SHIPPING_THRESHOLD = 50_000;
	public static final int SHIPPING_FEE = 3_000;
	public static final int MAX_CART_QTY = 99;
	public static final int MAX_CART_LINES = 50;
	public static final int LOW_STOCK_THRESHOLD = 10;
	public static final int LOGIN_MAX_FAILURES = 5;
	public static final int LOGIN_LOCK_MINUTES = 10;

	/** BR-005: 50,000원 이상 무료, 미만 3,000원 (상품이 없으면 0) */
	public static int shippingFee(int itemsAmount) {
		return itemsAmount <= 0 || itemsAmount >= FREE_SHIPPING_THRESHOLD ? 0 : SHIPPING_FEE;
	}

	public static LocalDate today() {
		return LocalDate.now(SEOUL);
	}

	/** 서울 기준 그날 00:00:00 */
	public static java.time.Instant startOfDay(LocalDate day) {
		return day.atStartOfDay(SEOUL).toInstant();
	}

	/** BR-022: 서울 기준 그날 23:59:59.999999 (PostgreSQL timestamptz 정밀도: 마이크로초) */
	public static java.time.Instant endOfDay(LocalDate day) {
		return day.plusDays(1).atStartOfDay(SEOUL).toInstant().minusNanos(1_000);
	}

	private static final Pattern LOGIN_ID = Pattern.compile("^[a-z0-9]{4,20}$");
	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
	private static final Pattern PHONE = Pattern.compile("^010-\\d{4}-\\d{4}$");
	private static final Pattern ZIPCODE = Pattern.compile("^\\d{5}$");
	private static final Pattern KOREAN_NAME = Pattern.compile("^[가-힣]{2,20}$");

	public static String loginId(String v) {
		return v != null && LOGIN_ID.matcher(v).matches() ? null : "아이디는 영문 소문자·숫자 4~20자입니다.";
	}

	public static String password(String v) {
		boolean ok = v != null && v.length() >= 8 && v.length() <= 20 && v.matches(".*[A-Za-z].*") && v.matches(".*\\d.*")
				&& v.matches(".*[^A-Za-z0-9].*");
		return ok ? null : "비밀번호는 8~20자, 영문·숫자·특수문자를 각 1개 이상 포함해야 합니다.";
	}

	public static String name(String v) {
		int len = v == null ? 0 : v.trim().length();
		return len >= 2 && len <= 20 ? null : "이름은 2~20자입니다.";
	}

	/** 받는 분: 완성된 한글 2~20자 */
	public static String koreanName(String v) {
		return v != null && KOREAN_NAME.matcher(v.trim()).matches() ? null : "받는 분은 한글 2~20자로 입력해 주세요.";
	}

	public static String email(String v) {
		return v != null && v.length() <= 100 && EMAIL.matcher(v).matches() ? null : "이메일 형식이 올바르지 않습니다.";
	}

	public static String phone(String v) {
		return v != null && PHONE.matcher(v).matches() ? null : "연락처는 010-0000-0000 형식입니다.";
	}

	public static String zipcode(String v) {
		return v != null && ZIPCODE.matcher(v).matches() ? null : "우편번호 5자리를 입력해 주세요.";
	}

	public static String required(String label, String v) {
		return v != null && !v.isBlank() ? null : label + "을(를) 입력해 주세요.";
	}

	public static String trim(String v) {
		return v == null ? "" : v.trim();
	}

	/** 필드 오류를 모아서 한 번에 VALIDATION_ERROR 로 던진다. */
	public static final class Errors {
		private final List<ApiException.FieldError> list = new ArrayList<>();

		public Errors check(String field, String reason) {
			if (reason != null && !reason.isEmpty()) {
				list.add(new ApiException.FieldError(field, reason));
			}
			return this;
		}

		public Errors require(boolean ok, String field, String reason) {
			return check(field, ok ? null : reason);
		}

		public void throwIfAny() {
			if (!list.isEmpty()) {
				throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "입력값을 확인해 주세요.", list);
			}
		}
	}

	public static Errors errors() {
		return new Errors();
	}

	/** LIKE 검색어의 와일드카드 문자를 이스케이프한다. */
	public static String likePattern(String keyword) {
		String escaped = keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
		return "%" + escaped.toLowerCase() + "%";
	}
}
