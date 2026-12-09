package com.sportive.cart;

import com.sportive.cart.CartDtos.AddRequest;
import com.sportive.cart.CartDtos.CartLine;
import com.sportive.cart.CartDtos.QuantityRequest;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cart-items")
public class CartController {

	private final CartService cartService;

	public CartController(CartService cartService) {
		this.cartService = cartService;
	}

	@GetMapping
	public List<CartLine> list(@AuthenticationPrincipal AuthMember me) {
		return cartService.list(me.memberId());
	}

	@PostMapping
	public ResponseEntity<Void> add(@AuthenticationPrincipal AuthMember me, @RequestBody AddRequest req) {
		cartService.add(me.memberId(), req.optionId(), req.quantity());
		return ResponseEntity.status(HttpStatus.CREATED).build();
	}

	@PatchMapping("/{cartItemId}")
	public ResponseEntity<Void> update(@AuthenticationPrincipal AuthMember me, @PathVariable Long cartItemId, @RequestBody QuantityRequest req) {
		cartService.updateQuantity(me.memberId(), cartItemId, req.quantity());
		return ResponseEntity.noContent().build();
	}

	/** DELETE /cart-items?ids=1,2 — ids 가 없으면 장바구니 비우기 */
	@DeleteMapping
	public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) List<Long> ids) {
		cartService.remove(me.memberId(), ids);
		return ResponseEntity.noContent().build();
	}
}
