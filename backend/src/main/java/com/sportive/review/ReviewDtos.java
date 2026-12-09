package com.sportive.review;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public final class ReviewDtos {

	private ReviewDtos() {
	}

	/** productName 은 내 리뷰·관리자 목록에서만 채운다 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ReviewDto(Long reviewId, Long productId, Long orderItemId, String memberLoginId, int rating, String content,
			Instant createdAt, @JsonProperty("isHidden") boolean isHidden, String productName) {

		public static ReviewDto from(Review r, String productName) {
			return new ReviewDto(r.getId(), r.getProductId(), r.getOrderItemId(), r.getMember().getLoginId(), r.getRating(),
					r.getContent(), r.getCreatedAt(), r.isHidden(), productName);
		}

		/** 공개 목록용 — 아이디 앞 2자만 노출, 주문 상품 ID 숨김 */
		public ReviewDto masked() {
			String id = memberLoginId.length() <= 2 ? memberLoginId : memberLoginId.substring(0, 2);
			return new ReviewDto(reviewId, productId, null, id + "***", rating, content, createdAt, isHidden, productName);
		}
	}

	public record ProductReviews(int reviewCount, double avgRating, List<Distribution> distribution, List<ReviewDto> content) {
		public record Distribution(int score, int count) {
		}
	}

	public record ReviewRequest(Long orderItemId, Integer rating, String content) {
	}

	public record HiddenRequest(@JsonProperty("isHidden") Boolean isHidden) {
	}
}
