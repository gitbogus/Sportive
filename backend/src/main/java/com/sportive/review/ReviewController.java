package com.sportive.review;

import com.sportive.review.ReviewDtos.ReviewDto;
import com.sportive.review.ReviewDtos.ReviewRequest;
import com.sportive.security.AuthMember;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {

	private final ReviewService reviewService;

	public ReviewController(ReviewService reviewService) {
		this.reviewService = reviewService;
	}

	@PostMapping("/reviews")
	public ResponseEntity<ReviewDto> create(@AuthenticationPrincipal AuthMember me, @RequestBody ReviewRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.create(me.memberId(), req.orderItemId(), req.rating(), req.content()));
	}

	@GetMapping("/reviews/me")
	public List<ReviewDto> mine(@AuthenticationPrincipal AuthMember me) {
		return reviewService.mine(me.memberId());
	}

	@PatchMapping("/reviews/{reviewId}")
	public ResponseEntity<Void> update(@AuthenticationPrincipal AuthMember me, @PathVariable Long reviewId, @RequestBody ReviewRequest req) {
		reviewService.update(me.memberId(), reviewId, req.rating(), req.content());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/reviews/{reviewId}")
	public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthMember me, @PathVariable Long reviewId) {
		reviewService.delete(me.memberId(), reviewId);
		return ResponseEntity.noContent().build();
	}
}
