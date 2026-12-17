package com.sportive.claim;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sportive.order.OrderStatus;
import java.time.Instant;
import java.util.List;

/** 교환 · 반품 (고도화 기획서 v1.2 CLM-001 ~ CLM-004, BR-030) */
public final class ClaimDtos {

	private ClaimDtos() {
	}

	public enum Type {
		EXCHANGE, RETURN
	}

	public enum Reason {
		CHANGE_OF_MIND, SIZE, DEFECT, WRONG_ITEM;

		/** 판매자 책임 사유(불량 · 오배송)는 반품 배송비를 받지 않는다 */
		public boolean sellerFault() {
			return this == DEFECT || this == WRONG_ITEM;
		}
	}

	public enum Status {
		REQUESTED, APPROVED, REJECTED, COMPLETED
	}

	public enum Action {
		APPROVE, REJECT, COMPLETE
	}

	/** 교환할 품목: newOptionId 를 비우면 같은 옵션으로 재발송 */
	public record ExchangeItemRequest(Long orderItemId, Long newOptionId) {
	}

	public record ClaimRequest(Type type, Reason reason, String content, List<ExchangeItemRequest> items) {
	}

	public record ProcessRequest(Action action, String rejectReason) {
	}

	public record ClaimItemDto(Long orderItemId, String productName, int quantity, Long oldOptionId, String oldOptionName, Long newOptionId,
			String newOptionName) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ClaimDto(Long claimId, String orderNo, String memberLoginId, OrderStatus orderStatus, int orderTotalAmount, Type type,
			Reason reason, String content, Status status, String rejectReason, int returnFee, Integer refundAmount, String requestedBy,
			Instant requestedAt, String processedBy, Instant processedAt, List<ClaimItemDto> items) {
	}

	public record OptionChoice(Long optionId, String name, int stock) {
	}

	/** 주문 품목과 교환 가능한 옵션 (같은 상품 · 같은 가격 · 판매 중) */
	public record ItemChoice(Long orderItemId, Long productId, String productName, Long optionId, String optionName, int unitPrice,
			int quantity, List<OptionChoice> options) {
	}

	/**
	 * GET /orders/{orderNo}/claim — 주문 상세 화면용.
	 * claim: 신청 내역(없으면 null), canRequest · deadline: 지금 신청할 수 있는지와 마감 시각,
	 * returnFee: 단순 변심 · 사이즈 사유로 반품할 때 차감할 배송비
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ClaimView(ClaimDto claim, boolean canRequest, Instant deadline, int returnFee, List<ItemChoice> items) {
	}
}
