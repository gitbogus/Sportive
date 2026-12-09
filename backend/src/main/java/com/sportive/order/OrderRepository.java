package com.sportive.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

	@Query("select o from Order o join fetch o.member where o.orderNo = :orderNo")
	Optional<Order> findByOrderNo(@Param("orderNo") String orderNo);

	/** 결제·취소·상태 변경은 주문 행을 잠그고 처리한다 (동시 요청 직렬화) */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Order o where o.orderNo = :orderNo")
	Optional<Order> lockByOrderNo(@Param("orderNo") String orderNo);

	@Query("""
			select o from Order o
			where o.member.id = :memberId
			  and (:status is null or o.status = :status)
			  and o.orderedAt >= :since
			order by o.orderedAt desc, o.id desc
			""")
	List<Order> findMine(@Param("memberId") Long memberId, @Param("status") OrderStatus status, @Param("since") Instant since);

	@Query(value = "SELECT nextval('orders_order_id_seq')", nativeQuery = true)
	long nextId();

	boolean existsByMemberIdAndStatusIn(Long memberId, java.util.Collection<OrderStatus> statuses);
}
