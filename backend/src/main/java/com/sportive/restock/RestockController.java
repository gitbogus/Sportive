package com.sportive.restock;

import com.sportive.restock.RestockService.RestockRequestDto;
import com.sportive.security.AuthMember;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 재입고 알림 신청 API (RST-001) — 로그인 필요 */
@RestController
public class RestockController {

	public record RestockRequest(Long optionId) {
	}

	private final RestockService restockService;

	public RestockController(RestockService restockService) {
		this.restockService = restockService;
	}

	@GetMapping("/restock-requests")
	public List<RestockRequestDto> mine(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) Long productId) {
		return restockService.mine(me.memberId(), productId);
	}

	@PostMapping("/restock-requests")
	public ResponseEntity<RestockRequestDto> request(@AuthenticationPrincipal AuthMember me, @RequestBody RestockRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(restockService.request(me.memberId(), req.optionId()));
	}

	@DeleteMapping("/restock-requests/{requestId}")
	public ResponseEntity<Void> cancel(@AuthenticationPrincipal AuthMember me, @PathVariable Long requestId) {
		restockService.cancel(me.memberId(), requestId);
		return ResponseEntity.noContent().build();
	}
}
