package com.sportive.wishlist;

import com.sportive.common.PageResponse;
import com.sportive.security.AuthMember;
import com.sportive.wishlist.WishlistService.WishItem;
import com.sportive.wishlist.WishlistService.WishState;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 찜 API (WSH-001 ~ WSH-004) — 로그인 필요 */
@RestController
public class WishlistController {

	private final WishlistService wishlistService;

	public WishlistController(WishlistService wishlistService) {
		this.wishlistService = wishlistService;
	}

	@GetMapping("/wishlist")
	public PageResponse<WishItem> list(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return wishlistService.list(me.memberId(), page, size);
	}

	@GetMapping("/wishlist/ids")
	public List<Long> ids(@AuthenticationPrincipal AuthMember me) {
		return wishlistService.productIds(me.memberId());
	}

	@PutMapping("/wishlist/{productId}")
	public WishState add(@AuthenticationPrincipal AuthMember me, @PathVariable Long productId) {
		return wishlistService.add(me.memberId(), productId);
	}

	@DeleteMapping("/wishlist/{productId}")
	public WishState remove(@AuthenticationPrincipal AuthMember me, @PathVariable Long productId) {
		return wishlistService.remove(me.memberId(), productId);
	}
}
