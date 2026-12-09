package com.sportive.cart;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

	List<CartItem> findByMemberIdOrderByIdAsc(Long memberId);

	Optional<CartItem> findByMemberIdAndOptionId(Long memberId, Long optionId);

	long countByMemberId(Long memberId);

	@Modifying
	@Query("delete from CartItem c where c.memberId = :memberId and c.id in :ids")
	int deleteByIds(@Param("memberId") Long memberId, @Param("ids") Collection<Long> ids);

	@Modifying
	@Query("delete from CartItem c where c.memberId = :memberId and c.optionId in :optionIds")
	int deleteByOptionIds(@Param("memberId") Long memberId, @Param("optionIds") Collection<Long> optionIds);

	@Modifying
	@Query("delete from CartItem c where c.memberId = :memberId")
	int deleteAllOf(@Param("memberId") Long memberId);
}
