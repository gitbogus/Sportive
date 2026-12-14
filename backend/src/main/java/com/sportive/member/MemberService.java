package com.sportive.member;

import com.sportive.cart.CartItemRepository;
import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.member.MemberDtos.AddressDto;
import com.sportive.member.MemberDtos.MemberDto;
import com.sportive.member.MemberDtos.UpdateMeRequest;
import com.sportive.order.OrderRepository;
import com.sportive.order.OrderStatus;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MemberService {

	private final MemberRepository memberRepository;
	private final AddressBookService addressBookService;
	private final OrderRepository orderRepository;
	private final CartItemRepository cartItemRepository;
	private final PasswordEncoder passwordEncoder;
	private final com.sportive.security.RefreshTokenService refreshTokenService;

	public MemberService(MemberRepository memberRepository, AddressBookService addressBookService, OrderRepository orderRepository,
			CartItemRepository cartItemRepository, PasswordEncoder passwordEncoder, com.sportive.security.RefreshTokenService refreshTokenService) {
		this.refreshTokenService = refreshTokenService;
		this.memberRepository = memberRepository;
		this.addressBookService = addressBookService;
		this.orderRepository = orderRepository;
		this.cartItemRepository = cartItemRepository;
		this.passwordEncoder = passwordEncoder;
	}

	public Member get(Long memberId) {
		return memberRepository.findById(memberId)
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "로그인이 필요합니다."));
	}

	@Transactional(readOnly = true)
	public MemberDto me(Long memberId) {
		return MemberDto.from(get(memberId));
	}

	public MemberDto update(Long memberId, UpdateMeRequest req) {
		Rules.Errors errors = Rules.errors()
				.check("name", Rules.name(req.name()))
				.check("phone", Rules.phone(req.phone()));
		AddressDto a = req.address();
		if (a != null) {
			errors.check("address.recipient", Rules.name(a.recipient()))
					.check("address.phone", Rules.phone(a.phone()))
					.check("address.zipcode", Rules.zipcode(a.zipcode()))
					.check("address.address1", Rules.required("주소", a.address1()));
		}
		errors.throwIfAny();
		Member m = get(memberId);
		m.setName(req.name().trim());
		m.setPhone(req.phone());
		if (a != null) {
			addressBookService.saveDefault(memberId, a);
		}
		return MemberDto.from(m);
	}

	@Transactional(readOnly = true)
	public AddressDto address(Long memberId) {
		return addressBookService.defaultAddress(memberId);
	}

	public void changePassword(Long memberId, String current, String next) {
		Member m = get(memberId);
		if (current == null || !passwordEncoder.matches(current, m.getPasswordHash())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD", "현재 비밀번호가 올바르지 않습니다.",
					List.of(new ApiException.FieldError("current", "현재 비밀번호가 올바르지 않습니다.")));
		}
		String reason = Rules.password(next);
		if (reason != null) {
			throw ApiException.validation(reason, "next", reason);
		}
		m.setPasswordHash(passwordEncoder.encode(next));
		refreshTokenService.revokeAll(memberId); // 다른 기기의 로그인 유지(Refresh)는 끊는다
	}

	/** MEM-007: 진행 중 주문이 있으면 탈퇴 불가 */
	public void withdraw(Long memberId) {
		Member m = get(memberId);
		if (orderRepository.existsByMemberIdAndStatusIn(memberId, OrderStatus.ACTIVE_STATUSES)) {
			throw ApiException.conflict("HAS_ACTIVE_ORDERS", "진행 중인 주문이 있어 탈퇴할 수 없습니다.");
		}
		cartItemRepository.deleteAllOf(memberId);
		m.setStatus(Member.Status.WITHDRAWN);
		refreshTokenService.revokeAll(memberId);
	}
}
