package com.sportive.coupon;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberCouponRepository extends JpaRepository<MemberCoupon, Long> {

	@Query("select mc from MemberCoupon mc join fetch mc.coupon where mc.member.id = :memberId order by mc.issuedAt desc, mc.id desc")
	List<MemberCoupon> findMine(@Param("memberId") Long memberId);

	@Query("select mc from MemberCoupon mc join fetch mc.coupon where mc.id = :id")
	Optional<MemberCoupon> findWithCoupon(@Param("id") Long id);

	/** 같은 쿠폰을 쓰는 주문 여러 건의 동시 결제를 직렬화한다 (BR-018) */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select mc from MemberCoupon mc join fetch mc.coupon where mc.id = :id")
	Optional<MemberCoupon> lockById(@Param("id") Long id);

	boolean existsByMemberIdAndCouponId(Long memberId, Long couponId);
}
