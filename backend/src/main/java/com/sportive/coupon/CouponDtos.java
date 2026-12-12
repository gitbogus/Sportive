package com.sportive.coupon;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class CouponDtos {

	private CouponDtos() {
	}

	// ── 관리자 ──

	public record CreateCouponRequest(String name, String code, Coupon.DiscountType discountType, Integer discountValue, Integer maxDiscount,
			Integer minOrderAmount, LocalDate validFrom, LocalDate validTo, Integer validDays, Coupon.IssueType issueType,
			Integer totalQuantity) {
	}

	/** 발급 뒤에는 할인 조건을 바꾸지 않는다: 이름과 상태만 */
	public record UpdateCouponRequest(String name, Coupon.Status status) {
	}

	/** memberIds 또는 all=true */
	public record IssueRequest(List<Long> memberIds, Boolean all) {
	}

	public record IssueResult(int issued, int skipped) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record CouponDto(Long couponId, String name, String code, Coupon.DiscountType discountType, int discountValue, Integer maxDiscount,
			int minOrderAmount, LocalDate validFrom, LocalDate validTo, Integer validDays, Coupon.IssueType issueType, Integer totalQuantity,
			int issuedCount, long usedCount, long discountTotal, Coupon.Status status, String createdBy, Instant createdAt) {

		public static CouponDto from(Coupon c, long usedCount, long discountTotal) {
			return new CouponDto(c.getId(), c.getName(), c.getCode(), c.getDiscountType(), c.getDiscountValue(), c.getMaxDiscount(),
					c.getMinOrderAmount(), c.validFromDate(), c.validToDate(), c.getValidDays(), c.getIssueType(), c.getTotalQuantity(),
					c.getIssuedCount(), usedCount, discountTotal, c.getStatus(), c.getCreatedBy(), c.getCreatedAt());
		}
	}

	// ── 회원 ──

	public record ClaimRequest(String code) {
	}

	/** 내 쿠폰함 (CPN-005) */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record MemberCouponDto(Long memberCouponId, Long couponId, String name, Coupon.DiscountType discountType, int discountValue,
			Integer maxDiscount, int minOrderAmount, MemberCoupon.View status, Instant validFrom, Instant expiresAt, boolean expiringSoon,
			Instant issuedAt, Instant usedAt, String usedOrderNo) {

		public static MemberCouponDto from(MemberCoupon mc, Instant now, String usedOrderNo) {
			Coupon c = mc.getCoupon();
			MemberCoupon.View view = mc.view(now);
			boolean soon = view == MemberCoupon.View.AVAILABLE && mc.getExpiresAt().isBefore(now.plus(java.time.Duration.ofDays(7)));
			return new MemberCouponDto(mc.getId(), c.getId(), c.getName(), c.getDiscountType(), c.getDiscountValue(), c.getMaxDiscount(),
					c.getMinOrderAmount(), view, c.getValidFrom(), mc.getExpiresAt(), soon, mc.getIssuedAt(), mc.getUsedAt(), usedOrderNo);
		}
	}

	/** 주문서 쿠폰 목록 (CPN-006): 사용 가능한 쿠폰은 예상 할인액, 불가한 쿠폰은 이유 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record CouponOption(Long memberCouponId, String name, Coupon.DiscountType discountType, int discountValue, Integer maxDiscount,
			int minOrderAmount, Instant expiresAt, int discount, boolean usable, MemberCoupon.Unusable reason) {
	}
}
