package com.sportive.review;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	boolean existsByOrderItemId(Long orderItemId);

	@Query("select r.orderItemId from Review r where r.orderItemId in :ids")
	List<Long> findReviewedItemIds(@Param("ids") Collection<Long> ids);

	@Query("select r from Review r join fetch r.member where r.productId = :productId and r.hidden = false")
	List<Review> findVisibleByProduct(@Param("productId") Long productId);

	@Query("select r from Review r where r.member.id = :memberId order by r.createdAt desc")
	List<Review> findByMember(@Param("memberId") Long memberId);

	@Query("""
			select r from Review r join fetch r.member m, com.sportive.product.Product p
			where p.id = r.productId
			  and (lower(r.content) like :kw escape '\\' or lower(p.name) like :kw escape '\\' or lower(m.loginId) like :kw escape '\\')
			order by r.createdAt desc
			""")
	List<Review> search(@Param("kw") String likePattern);
}
