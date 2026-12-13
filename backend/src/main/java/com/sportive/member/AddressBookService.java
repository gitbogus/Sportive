package com.sportive.member;

import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import java.util.List;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 배송지 관리 (UX-005). 회원당 최대 10개, 기본 배송지는 항상 1개(배송지가 있으면).
 * 첫 배송지는 자동으로 기본, 기본 배송지를 지우면 가장 먼저 등록한 배송지가 기본이 된다.
 */
@Service
@Transactional
public class AddressBookService {

	public static final int MAX_ADDRESSES = 10;

	public record AddressItem(Long addressId, String alias, String recipient, String phone, String zipcode, String address1,
			String address2, boolean isDefault) {
		static AddressItem from(MemberAddress a) {
			return new AddressItem(a.getId(), a.getAlias(), a.getRecipient(), a.getPhone(), a.getZipcode(), a.getAddress1(), a.getAddress2(),
					a.isDefaultAddress());
		}
	}

	public record AddressRequest(String alias, String recipient, String phone, String zipcode, String address1, String address2,
			Boolean isDefault) {
	}

	private final MemberAddressRepository repository;
	private final NamedParameterJdbcTemplate jdbc;

	public AddressBookService(MemberAddressRepository repository, NamedParameterJdbcTemplate jdbc) {
		this.repository = repository;
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public List<AddressItem> list(Long memberId) {
		return repository.findByMemberIdOrderByDefaultAddressDescIdAsc(memberId).stream().map(AddressItem::from).toList();
	}

	public AddressItem create(Long memberId, AddressRequest req) {
		validate(req);
		lockMember(memberId);
		long count = repository.countByMemberId(memberId);
		if (count >= MAX_ADDRESSES) {
			throw ApiException.conflict("ADDRESS_LIMIT", "배송지는 최대 " + MAX_ADDRESSES + "개까지 저장할 수 있습니다.");
		}
		boolean makeDefault = count == 0 || Boolean.TRUE.equals(req.isDefault());
		if (makeDefault) {
			clearDefault(memberId);
		}
		MemberAddress a = new MemberAddress(memberId, req.alias().trim(), makeDefault);
		apply(a, req);
		return AddressItem.from(repository.saveAndFlush(a));
	}

	public AddressItem update(Long memberId, Long addressId, AddressRequest req) {
		validate(req);
		lockMember(memberId);
		MemberAddress a = get(memberId, addressId);
		a.setAlias(req.alias().trim());
		apply(a, req);
		if (Boolean.TRUE.equals(req.isDefault()) && !a.isDefaultAddress()) {
			clearDefault(memberId);
			a.setDefaultAddress(true);
		}
		return AddressItem.from(repository.saveAndFlush(a));
	}

	public AddressItem makeDefault(Long memberId, Long addressId) {
		lockMember(memberId);
		MemberAddress a = get(memberId, addressId);
		if (!a.isDefaultAddress()) {
			clearDefault(memberId);
			a.setDefaultAddress(true);
			repository.saveAndFlush(a);
		}
		return AddressItem.from(a);
	}

	public void delete(Long memberId, Long addressId) {
		lockMember(memberId);
		MemberAddress a = get(memberId, addressId);
		boolean wasDefault = a.isDefaultAddress();
		repository.delete(a);
		repository.flush();
		if (wasDefault) {
			repository.findByMemberIdOrderByDefaultAddressDescIdAsc(memberId).stream().findFirst().ifPresent(next -> {
				next.setDefaultAddress(true);
				repository.saveAndFlush(next);
			});
		}
	}

	/** 기존 화면(회원정보 수정)의 "배송지" = 기본 배송지. 없으면 새로 만든다 */
	public void saveDefault(Long memberId, MemberDtos.AddressDto dto) {
		lockMember(memberId);
		MemberAddress a = repository.findFirstByMemberIdAndDefaultAddressTrue(memberId)
				.orElseGet(() -> new MemberAddress(memberId, MemberAddress.DEFAULT_ALIAS, true));
		a.setRecipient(dto.recipient().trim());
		a.setPhone(dto.phone());
		a.setZipcode(dto.zipcode());
		a.setAddress1(dto.address1().trim());
		a.setAddress2(Rules.trim(dto.address2()));
		repository.saveAndFlush(a);
	}

	@Transactional(readOnly = true)
	public MemberDtos.AddressDto defaultAddress(Long memberId) {
		return repository.findFirstByMemberIdAndDefaultAddressTrue(memberId).map(MemberDtos.AddressDto::from).orElse(null);
	}

	private MemberAddress get(Long memberId, Long addressId) {
		return repository.findByIdAndMemberId(addressId, memberId)
				.orElseThrow(() -> ApiException.notFound("ADDRESS_NOT_FOUND", "배송지를 찾을 수 없습니다."));
	}

	/** 기본 배송지 유일 인덱스와 충돌하지 않도록 먼저 해제하고 바로 반영한다 */
	private void clearDefault(Long memberId) {
		repository.flush();
		jdbc.update("UPDATE member_address SET is_default = FALSE WHERE member_id = :m AND is_default",
				java.util.Map.of("m", memberId));
		repository.findByMemberIdOrderByDefaultAddressDescIdAsc(memberId).forEach(x -> x.setDefaultAddress(false)); // 영속성 컨텍스트와 맞춤
	}

	private void lockMember(Long memberId) {
		jdbc.queryForList("SELECT member_id FROM member WHERE member_id = :m FOR UPDATE", java.util.Map.of("m", memberId));
	}

	private static void apply(MemberAddress a, AddressRequest req) {
		a.setRecipient(req.recipient().trim());
		a.setPhone(req.phone());
		a.setZipcode(req.zipcode());
		a.setAddress1(req.address1().trim());
		a.setAddress2(Rules.trim(req.address2()));
	}

	private static void validate(AddressRequest req) {
		String alias = Rules.trim(req.alias());
		Rules.errors()
				.require(!alias.isEmpty() && alias.length() <= 20, "alias", "배송지 이름은 1~20자입니다.")
				.check("recipient", Rules.koreanName(req.recipient()))
				.check("phone", Rules.phone(req.phone()))
				.check("zipcode", Rules.zipcode(req.zipcode()))
				.check("address1", Rules.required("주소", req.address1()))
				.require(Rules.trim(req.address1()).length() <= 200, "address1", "200자 이하")
				.require(Rules.trim(req.address2()).length() <= 200, "address2", "200자 이하")
				.throwIfAny();
	}
}
