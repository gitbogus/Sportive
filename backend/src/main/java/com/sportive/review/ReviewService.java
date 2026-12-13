package com.sportive.review;

import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import com.sportive.order.OrderItem;
import com.sportive.order.OrderItemRepository;
import com.sportive.order.OrderStatus;
import com.sportive.product.Product;
import com.sportive.product.ProductRepository;
import com.sportive.review.ReviewDtos.ReviewDto;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReviewService {

	private final ReviewRepository reviewRepository;
	private final OrderItemRepository orderItemRepository;
	private final MemberRepository memberRepository;
	private final ProductRepository productRepository;
	private final com.sportive.point.PointService pointService;

	public ReviewService(ReviewRepository reviewRepository, OrderItemRepository orderItemRepository, MemberRepository memberRepository,
			ProductRepository productRepository, com.sportive.point.PointService pointService) {
		this.pointService = pointService;
		this.reviewRepository = reviewRepository;
		this.orderItemRepository = orderItemRepository;
		this.memberRepository = memberRepository;
		this.productRepository = productRepository;
	}

	private static void validate(Integer rating, String content) {
		int len = content == null ? 0 : content.trim().length();
		Rules.errors()
				.require(rating != null && rating >= 1 && rating <= 5, "rating", "평점은 1~5점입니다.")
				.require(len >= 10 && len <= 1000, "content", "내용은 10~1,000자입니다.")
				.throwIfAny();
	}

	/** REV-001: 본인이 구매 확정한 주문 상품에만, 상품당 1회 */
	public ReviewDto create(Long memberId, Long orderItemId, Integer rating, String content) {
		if (orderItemId == null) {
			throw ApiException.validation("주문 상품을 선택해 주세요.", "orderItemId", "필수");
		}
		OrderItem item = orderItemRepository.findWithOrder(orderItemId)
				.orElseThrow(() -> ApiException.notFound("ORDER_ITEM_NOT_FOUND", "주문 상품을 찾을 수 없습니다."));
		if (!item.getOrder().getMember().getId().equals(memberId)) {
			throw ApiException.forbidden("본인이 구매한 상품만 리뷰를 작성할 수 있습니다.");
		}
		if (item.getOrder().getStatus() != OrderStatus.CONFIRMED) {
			throw ApiException.conflict("REVIEW_NOT_ALLOWED", "구매 확정된 상품만 리뷰를 작성할 수 있습니다.");
		}
		if (reviewRepository.existsByOrderItemId(orderItemId)) {
			throw ApiException.conflict("ALREADY_REVIEWED", "이미 리뷰를 작성한 상품입니다.");
		}
		validate(rating, content);
		Member member = memberRepository.getReferenceById(memberId);
		Review review = reviewRepository.save(new Review(item.getProductId(), orderItemId, member, rating, content.trim(), Instant.now()));
		pointService.earnForReview(memberId, orderItemId, item.getOrder().getId(), item.getOrder().getMember().getLoginId()); // PNT-002
		return ReviewDto.from(review, item.getProductName());
	}

	@Transactional(readOnly = true)
	public List<ReviewDto> mine(Long memberId) {
		List<Review> reviews = reviewRepository.findByMember(memberId);
		Map<Long, String> names = productNames(reviews);
		return reviews.stream().map(r -> ReviewDto.from(r, names.getOrDefault(r.getProductId(), "(삭제된 상품)"))).toList();
	}

	private Review own(Long memberId, Long reviewId) {
		Review r = reviewRepository.findById(reviewId).orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "리뷰를 찾을 수 없습니다."));
		if (!r.getMember().getId().equals(memberId)) {
			throw ApiException.forbidden("본인 리뷰만 수정·삭제할 수 있습니다.");
		}
		return r;
	}

	public void update(Long memberId, Long reviewId, Integer rating, String content) {
		Review r = own(memberId, reviewId);
		validate(rating, content);
		r.setRating(rating);
		r.setContent(content.trim());
	}

	public void delete(Long memberId, Long reviewId) {
		reviewRepository.delete(own(memberId, reviewId));
	}

	// ── 관리자 ──

	@Transactional(readOnly = true)
	public List<ReviewDto> adminSearch(String keyword) {
		String pattern = keyword == null || keyword.isBlank() ? "%" : Rules.likePattern(keyword.trim());
		List<Review> reviews = reviewRepository.search(pattern);
		Map<Long, String> names = productNames(reviews);
		return reviews.stream().map(r -> ReviewDto.from(r, names.getOrDefault(r.getProductId(), ""))).toList();
	}

	public void setHidden(Long reviewId, Boolean hidden) {
		if (hidden == null) {
			throw ApiException.validation("isHidden 값이 필요합니다.", "isHidden", "필수");
		}
		Review r = reviewRepository.findById(reviewId).orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "리뷰를 찾을 수 없습니다."));
		r.setHidden(hidden);
	}

	private Map<Long, String> productNames(List<Review> reviews) {
		List<Long> ids = reviews.stream().map(Review::getProductId).distinct().toList();
		return productRepository.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Product::getName, (a, b) -> a));
	}
}
