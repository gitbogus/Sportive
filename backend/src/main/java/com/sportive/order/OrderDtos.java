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
			int itemsAmount, int shippingFee, int couponDiscount, String couponName, Long memberCouponId, int pointUsed, int pointEarned,
			int expectedPointEarn, int totalAmount, String receiverName,
			String receiverPhone, String shippingAddress, Instant orderedAt, String trackingNo, List<HistoryDto> history,
			@JsonProperty("isTest") boolean isTest) {

		public static OrderDto from(Order o, Set<Long> reviewedItemIds) {
			return new OrderDto(o.getId(), o.getOrderNo(), o.getMember().getId(), o.getMember().getLoginId(), o.getStatus(),
					o.getItems().stream().map(i -> new OrderItemDto(i.getId(), i.getProductId(), i.getOptionId(), i.getProductName(),
							i.getOptionName(), i.getUnitPrice(), i.getQuantity(), i.getLineAmount(), reviewedItemIds.contains(i.getId())))
							.toList(),
					o.getItemsAmount(), o.getShippingFee(), o.getCouponDiscount(), o.getCouponName(), o.getMemberCouponId(), o.getPointUsed(),
					o.getPointEarned(), com.sportive.point.PointService.purchaseEarn(o.getItemsAmount(), o.getCouponDiscount(), o.getPointUsed()),
					o.getTotalAmount(),
					o.getReceiverName(), o.getReceiverPhone(),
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

	/** memberCouponId: 적용해 볼 회원 쿠폰 (없으면 쿠폰 없이 계산), pointToUse: 사용해 볼 적립금 (한도를 넘으면 한도까지만 반영) */
	public record PreviewRequest(List<LineRequest> lines, Long memberCouponId, Integer pointToUse) {
	}

	/** coupons: 내 쿠폰 중 기간 안의 미사용 쿠폰, 사용 가능 여부·예상 할인액 (CPN-006) */
	/** pointBalance · maxUsablePoint: 적립금 잔액과 이 주문에 쓸 수 있는 최대 금액 (BR-014 · 015), expectedPointEarn: 구매 확정 시 적립 예정 */
	public record PreviewResponse(List<CartLine> items, int itemsAmount, int shippingFee, int couponDiscount, Long memberCouponId, int pointUsed,
			int totalAmount, int pointBalance, int maxUsablePoint, int expectedPointEarn, int freeShippingThreshold, int amountToFreeShipping,
			List<com.sportive.coupon.CouponDtos.CouponOption> coupons) {
	}

	public record CreateOrderRequest(List<LineRequest> lines, Boolean fromCart, String receiverName, String receiverPhone, String zipcode,
			String address1, String address2, Long memberCouponId, Integer pointToUse) {
	}

	public record PayRequest(String orderNo, String cardNumber) {
	}

	public record StatusRequest(OrderStatus status) {
	}
}
