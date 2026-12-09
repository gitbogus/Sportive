package com.sportive.cart;

import com.sportive.cart.CartDtos.CartLine;
import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.product.Product;
import com.sportive.product.ProductOption;
import com.sportive.product.ProductOptionRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CartService {

	private final CartItemRepository cartRepository;
	private final ProductOptionRepository optionRepository;

	public CartService(CartItemRepository cartRepository, ProductOptionRepository optionRepository) {
		this.cartRepository = cartRepository;
		this.optionRepository = optionRepository;
	}

	@Transactional(readOnly = true)
	public List<CartLine> list(Long memberId) {
		List<CartItem> items = cartRepository.findByMemberIdOrderByIdAsc(memberId);
		Map<Long, ProductOption> options = optionRepository.findWithProduct(items.stream().map(CartItem::getOptionId).toList())
				.stream().collect(Collectors.toMap(ProductOption::getId, Function.identity()));
		return items.stream()
				.filter(i -> options.containsKey(i.getOptionId()))
				.map(i -> CartLine.of(i.getId(), options.get(i.getOptionId()), i.getQuantity()))
				.toList();
	}

	/** CART-001~004: 같은 옵션은 수량을 합치고, 재고·최대 수량·최대 품목 수를 검사한다 */
	public void add(Long memberId, Long optionId, Integer quantity) {
		if (optionId == null) {
			throw ApiException.validation("옵션을 선택해 주세요.", "optionId", "필수");
		}
		if (quantity == null || quantity < 1) {
			throw ApiException.validation("수량은 1개 이상이어야 합니다.", "quantity", "1 이상");
		}
		ProductOption o = optionRepository.findOneWithProduct(optionId)
				.orElseThrow(() -> ApiException.notFound("OPTION_NOT_FOUND", "상품 옵션을 찾을 수 없습니다."));
		if (o.getProduct().getStatus() == Product.Status.STOPPED) {
			throw ApiException.conflict("PRODUCT_NOT_ON_SALE", "판매가 종료된 상품입니다.");
		}
		CartItem line = cartRepository.findByMemberIdAndOptionId(memberId, optionId).orElse(null);
		int total = (line == null ? 0 : line.getQuantity()) + quantity;
		if (total > Rules.MAX_CART_QTY) {
			throw ApiException.conflict("CART_QUANTITY_LIMIT", "한 옵션은 최대 " + Rules.MAX_CART_QTY + "개까지 담을 수 있습니다.");
		}
		if (total > o.getStock()) {
			throw ApiException.conflict("OUT_OF_STOCK", o.getStock() > 0 ? "재고가 부족합니다. (현재 " + o.getStock() + "개)" : "품절된 옵션입니다.");
		}
		if (line != null) {
			line.setQuantity(total);
			return;
		}
		if (cartRepository.countByMemberId(memberId) >= Rules.MAX_CART_LINES) {
			throw ApiException.conflict("CART_LIMIT_EXCEEDED", "장바구니에는 최대 " + Rules.MAX_CART_LINES + "개 품목까지 담을 수 있습니다.");
		}
		cartRepository.save(new CartItem(memberId, optionId, quantity));
	}

	public void updateQuantity(Long memberId, Long cartItemId, Integer quantity) {
		CartItem line = cartRepository.findById(cartItemId)
				.filter(c -> c.getMemberId().equals(memberId))
				.orElseThrow(() -> ApiException.notFound("CART_ITEM_NOT_FOUND", "장바구니 상품을 찾을 수 없습니다."));
		if (quantity == null || quantity < 1 || quantity > Rules.MAX_CART_QTY) {
			throw ApiException.validation("수량은 1~" + Rules.MAX_CART_QTY + "개입니다.", "quantity", "1~" + Rules.MAX_CART_QTY);
		}
		int stock = optionRepository.findById(line.getOptionId()).map(ProductOption::getStock).orElse(0);
		if (quantity > stock) {
			throw ApiException.conflict("OUT_OF_STOCK", "재고가 부족합니다. (현재 " + stock + "개)");
		}
		line.setQuantity(quantity);
	}

	/** ids 가 없으면 전체 삭제 */
	public void remove(Long memberId, List<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			cartRepository.deleteAllOf(memberId);
		} else {
			cartRepository.deleteByIds(memberId, ids);
		}
	}
}
