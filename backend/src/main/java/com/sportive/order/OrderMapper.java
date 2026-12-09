package com.sportive.order;

import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.review.ReviewRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 주문 → 응답 DTO. 품목별 리뷰 작성 여부(reviewed)를 한 번의 쿼리로 채운다. */
@Component
public class OrderMapper {

	private final ReviewRepository reviewRepository;

	public OrderMapper(ReviewRepository reviewRepository) {
		this.reviewRepository = reviewRepository;
	}

	public List<OrderDto> toDtos(List<Order> orders) {
		List<Long> itemIds = orders.stream().flatMap(o -> o.getItems().stream()).map(OrderItem::getId).toList();
		Set<Long> reviewed = itemIds.isEmpty() ? Set.of() : new HashSet<>(reviewRepository.findReviewedItemIds(itemIds));
		return orders.stream().map(o -> OrderDto.from(o, reviewed)).toList();
	}

	public OrderDto toDto(Order order) {
		return toDtos(List.of(order)).get(0);
	}
}
