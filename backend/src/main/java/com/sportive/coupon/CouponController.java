package com.sportive.coupon;

import com.sportive.common.PageResponse;
import com.sportive.coupon.CouponDtos.ClaimRequest;
import com.sportive.coupon.CouponDtos.CouponDto;
import com.sportive.coupon.CouponDtos.CreateCouponRequest;
import com.sportive.coupon.CouponDtos.IssueRequest;
import com.sportive.coupon.CouponDtos.IssueResult;
import com.sportive.coupon.CouponDtos.MemberCouponDto;
import com.sportive.coupon.CouponDtos.UpdateCouponRequest;
import com.sportive.security.AuthMember;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 회원 쿠폰 API(/coupons) + 관리자 쿠폰 API(/admin/coupons, SecurityConfig 에서 ADMIN 만 허용) */
@RestController
public class CouponController {

	private final CouponService couponService;

	public CouponController(CouponService couponService) {
		this.couponService = couponService;
	}

	// ── 회원 ──

	@GetMapping("/coupons/me")
	public List<MemberCouponDto> mine(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) MemberCoupon.View status) {
		return couponService.mine(me.memberId(), status);
	}

	@PostMapping("/coupons/claim")
	public ResponseEntity<MemberCouponDto> claim(@AuthenticationPrincipal AuthMember me, @RequestBody ClaimRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(couponService.claim(me.memberId(), req.code()));
	}

	// ── 관리자 ──

	@GetMapping("/admin/coupons")
	public PageResponse<CouponDto> list(@RequestParam(required = false) Coupon.Status status, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return couponService.list(status, page, size);
	}

	@GetMapping("/admin/coupons/{couponId}")
	public CouponDto get(@PathVariable Long couponId) {
		return couponService.get(couponId);
	}

	@PostMapping("/admin/coupons")
	public ResponseEntity<CouponDto> create(@AuthenticationPrincipal AuthMember admin, @RequestBody CreateCouponRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(couponService.create(admin, req));
	}

	@PatchMapping("/admin/coupons/{couponId}")
	public CouponDto update(@AuthenticationPrincipal AuthMember admin, @PathVariable Long couponId, @RequestBody UpdateCouponRequest req) {
		return couponService.update(admin, couponId, req);
	}

	@PostMapping("/admin/coupons/{couponId}/issue")
	public IssueResult issue(@AuthenticationPrincipal AuthMember admin, @PathVariable Long couponId, @RequestBody IssueRequest req) {
		return couponService.issue(admin, couponId, req);
	}
}
