package com.sportive.member;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, Long> {

	/** 기본 배송지 먼저, 그다음 등록순 */
	List<MemberAddress> findByMemberIdOrderByDefaultAddressDescIdAsc(Long memberId);

	Optional<MemberAddress> findByIdAndMemberId(Long id, Long memberId);

	Optional<MemberAddress> findFirstByMemberIdAndDefaultAddressTrue(Long memberId);

	long countByMemberId(Long memberId);
}
