package com.sportive.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByIdempotencyKey(String idempotencyKey);

	List<Payment> findByOrderIdOrderByIdAsc(Long orderId);

	boolean existsByOrderIdAndStatus(Long orderId, Payment.Status status);
}
