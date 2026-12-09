package com.sportive.product;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductOptionRepository extends JpaRepository<ProductOption, Long> {

	@Query("select o from ProductOption o join fetch o.product where o.id in :ids")
	List<ProductOption> findWithProduct(@Param("ids") Collection<Long> ids);

	@Query("select o from ProductOption o join fetch o.product where o.id = :id")
	Optional<ProductOption> findOneWithProduct(@Param("id") Long id);

	/** 재고 변경 전 행 잠금 — 교착을 피하려고 항상 option_id 오름차순으로 잠근다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from ProductOption o join fetch o.product where o.id in :ids order by o.id")
	List<ProductOption> lockAll(@Param("ids") Collection<Long> ids);
}
