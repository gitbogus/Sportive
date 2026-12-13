package com.sportive.point;

import com.sportive.common.PageResponse;
import com.sportive.point.PointDtos.AdminPointRequest;
import com.sportive.point.PointDtos.PointHistoryDto;
import com.sportive.point.PointDtos.PointSummary;
import com.sportive.security.AuthMember;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 회원 적립금 API(/points) + 관리자 지급 · 회수(/admin/members/{id}/points, SecurityConfig 에서 ADMIN 만 허용) */
@RestController
public class PointController {

	private final PointService pointService;

	public PointController(PointService pointService) {
		this.pointService = pointService;
	}

	@GetMapping("/points/me")
	public PointSummary mine(@AuthenticationPrincipal AuthMember me) {
		return pointService.summary(me.memberId());
	}

	@GetMapping("/points/me/history")
	public PageResponse<PointHistoryDto> myHistory(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return pointService.history(me.memberId(), page, size);
	}

	@GetMapping("/admin/members/{memberId}/points")
	public PointSummary memberSummary(@PathVariable Long memberId) {
		return pointService.summary(memberId);
	}

	@GetMapping("/admin/members/{memberId}/points/history")
	public PageResponse<PointHistoryDto> memberHistory(@PathVariable Long memberId, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return pointService.history(memberId, page, size);
	}

	@PostMapping("/admin/members/{memberId}/points")
	public PointSummary adjust(@AuthenticationPrincipal AuthMember admin, @PathVariable Long memberId, @RequestBody AdminPointRequest req) {
		return pointService.adminAdjust(admin.loginId(), memberId, req.amount(), req.memo());
	}
}
