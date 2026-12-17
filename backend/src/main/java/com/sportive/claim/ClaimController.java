package com.sportive.claim;

import com.sportive.claim.ClaimDtos.ClaimDto;
import com.sportive.claim.ClaimDtos.ClaimRequest;
import com.sportive.claim.ClaimDtos.ClaimView;
import com.sportive.claim.ClaimDtos.ProcessRequest;
import com.sportive.claim.ClaimDtos.Status;
import com.sportive.common.PageResponse;
import com.sportive.security.AuthMember;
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

@RestController
public class ClaimController {

	private final ClaimService claimService;

	public ClaimController(ClaimService claimService) {
		this.claimService = claimService;
	}

	@GetMapping("/orders/{orderNo}/claim")
	public ClaimView view(@AuthenticationPrincipal AuthMember me, @PathVariable String orderNo) {
		return claimService.view(me, orderNo);
	}

	@PostMapping("/orders/{orderNo}/claims")
	public ResponseEntity<ClaimDto> request(@AuthenticationPrincipal AuthMember me, @PathVariable String orderNo,
			@RequestBody ClaimRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(claimService.request(me, orderNo, req));
	}

	@GetMapping("/admin/claims")
	public PageResponse<ClaimDto> list(@RequestParam(required = false) Status status, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return claimService.list(status, page, size);
	}

	@PatchMapping("/admin/claims/{claimId}")
	public ClaimDto process(@AuthenticationPrincipal AuthMember admin, @PathVariable Long claimId, @RequestBody ProcessRequest req) {
		return claimService.process(admin, claimId, req);
	}
}
