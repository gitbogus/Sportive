package com.sportive.order;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

	@Query("select i from OrderItem i join fetch i.order o join fetch o.member where i.id = :id")
	Optional<OrderItem> findWithOrder(@Param("id") Long id);
}
