package com.sportive.coupon;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

	boolean existsByCode(String code);

	/** 발급 수량을 지키기 위해 쿠폰 행을 잠그고 발급한다 (코드 등록·관리자 지급 동시 요청 직렬화) */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Coupon c where c.id = :id")
	Optional<Coupon> lockById(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Coupon c where c.code = :code")
	Optional<Coupon> lockByCode(@Param("code") String code);

	@Query("""
			select c from Coupon c
			where c.issueType = com.sportive.coupon.Coupon.IssueType.SIGNUP
			  and c.status = com.sportive.coupon.Coupon.Status.ACTIVE
			  and c.validFrom <= :now and c.validTo >= :now
			order by c.id
			""")
	List<Coupon> findSignupCoupons(@Param("now") Instant now);

	@Query("select c from Coupon c where (:status is null or c.status = :status) order by c.id desc")
	Page<Coupon> search(@Param("status") Coupon.Status status, Pageable pageable);
}
