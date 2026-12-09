package com.sportive.cart;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sportive.product.Product;
import com.sportive.product.ProductOption;

public final class CartDtos {

	private CartDtos() {
	}

	/** 장바구니·주문서 한 줄. 구매할 수 없으면 available=false 와 사유를 준다. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record CartLine(Long cartItemId, Long optionId, Long productId, Long categoryId, String productName, String brand,
			String optionName, String color, Integer artIndex, int unitPrice, int quantity, int stock, boolean available, String unavailableReason) {

		public static CartLine of(Long cartItemId, ProductOption o, int quantity) {
			Product p = o.getProduct();
			String reason = null;
			if (p.getStatus() == Product.Status.STOPPED) {
				reason = "판매 종료";
			} else if (o.getStock() <= 0) {
				reason = "품절";
			} else if (o.getStock() < quantity) {
				reason = "재고 부족 (" + o.getStock() + "개 남음)";
			}
			return new CartLine(cartItemId, o.getId(), p.getId(), p.getCategoryId(), p.getName(), p.getBrand(), o.displayName(),
					o.getColor(), p.getArtIndex(), o.unitPrice(), quantity, o.getStock(), reason == null, reason);
		}

		public int lineAmount() {
			return unitPrice * quantity;
		}
	}

	public record AddRequest(Long optionId, Integer quantity) {
	}

	public record QuantityRequest(Integer quantity) {
	}
}
