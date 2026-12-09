package com.sportive.order;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sportive.cart.CartDtos.CartLine;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class OrderDtos {

	private OrderDtos() {
	}

	public record OrderItemDto(Long orderItemId, Long productId, Long optionId, String productName, String optionName, int unitPrice,
			int quantity, int lineAmount, boolean reviewed) {
	}

	public record HistoryDto(OrderStatus fromStatus, OrderStatus toStatus, String changedBy, Instant changedAt) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record OrderDto(Long orderId, String orderNo, Long memberId, String memberLoginId, OrderStatus status, List<OrderItemDto> items,
			int itemsAmount, int shippingFee, int totalAmount, String receiverName, String receiverPhone, String shippingAddress,
			Instant orderedAt, String trackingNo, List<HistoryDto> history, @JsonProperty("isTest") boolean isTest) {

		public static OrderDto from(Order o, Set<Long> reviewedItemIds) {
			return new OrderDto(o.getId(), o.getOrderNo(), o.getMember().getId(), o.getMember().getLoginId(), o.getStatus(),
					o.getItems().stream().map(i -> new OrderItemDto(i.getId(), i.getProductId(), i.getOptionId(), i.getProductName(),
							i.getOptionName(), i.getUnitPrice(), i.getQuantity(), i.getLineAmount(), reviewedItemIds.contains(i.getId())))
							.toList(),
					o.getItemsAmount(), o.getShippingFee(), o.getTotalAmount(), o.getReceiverName(), o.getReceiverPhone(),
					o.getShippingAddress(), o.getOrderedAt(), o.getTrackingNo(),
					o.getHistory().stream().map(h -> new HistoryDto(h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getChangedAt()))
							.toList(),
					o.isTest());
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record PaymentDto(Long paymentId, String orderNo, String idempotencyKey, int amount, String cardLast4, Payment.Status status,
			String failReason, Instant paidAt) {

		public static PaymentDto from(Payment p) {
			return new PaymentDto(p.getId(), p.getOrder().getOrderNo(), p.getIdempotencyKey(), p.getAmount(), p.getCardLast4(),
					p.getStatus(), p.getFailReason(), p.getPaidAt());
		}
	}

	/** GET /orders/{orderNo} — 결제 정보는 성공 건 우선, 없으면 마지막 시도 */
	public record OrderDetailResponse(OrderDto order, PaymentDto payment) {
	}

	public record LineRequest(Long optionId, Integer quantity) {
	}

	public record PreviewRequest(List<LineRequest> lines) {
	}

	public record PreviewResponse(List<CartLine> items, int itemsAmount, int shippingFee, int totalAmount) {
	}

	public record CreateOrderRequest(List<LineRequest> lines, Boolean fromCart, String receiverName, String receiverPhone, String zipcode,
			String address1, String address2) {
	}

	public record PayRequest(String orderNo, String cardNumber) {
	}

	public record StatusRequest(OrderStatus status) {
	}
}
