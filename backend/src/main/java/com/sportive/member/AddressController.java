package com.sportive.member;

import com.sportive.member.AddressBookService.AddressItem;
import com.sportive.member.AddressBookService.AddressRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 배송지 관리 (UX-005). 기존 GET /members/me/address 는 기본 배송지를 돌려준다 */
@RestController
public class AddressController {

	private final AddressBookService addressBookService;

	public AddressController(AddressBookService addressBookService) {
		this.addressBookService = addressBookService;
	}

	@GetMapping("/members/me/addresses")
	public List<AddressItem> list(@AuthenticationPrincipal AuthMember me) {
		return addressBookService.list(me.memberId());
	}

	@PostMapping("/members/me/addresses")
	public ResponseEntity<AddressItem> create(@AuthenticationPrincipal AuthMember me, @RequestBody AddressRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(addressBookService.create(me.memberId(), req));
	}

	@PutMapping("/members/me/addresses/{addressId}")
	public AddressItem update(@AuthenticationPrincipal AuthMember me, @PathVariable Long addressId, @RequestBody AddressRequest req) {
		return addressBookService.update(me.memberId(), addressId, req);
	}

	@PatchMapping("/members/me/addresses/{addressId}/default")
	public AddressItem makeDefault(@AuthenticationPrincipal AuthMember me, @PathVariable Long addressId) {
		return addressBookService.makeDefault(me.memberId(), addressId);
	}

	@DeleteMapping("/members/me/addresses/{addressId}")
	public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthMember me, @PathVariable Long addressId) {
		addressBookService.delete(me.memberId(), addressId);
		return ResponseEntity.noContent().build();
	}
}
