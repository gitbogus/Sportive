package com.sportive.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "payment")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

	public enum Status {
		SUCCESS, FAILED, CANCELLED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "payment_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "order_id")
	private Order order;

	private String idempotencyKey;
	private int amount;
	private String cardLast4;

	@Enumerated(EnumType.STRING)
	private Status status;

	private String failReason;
	private Instant paidAt = Instant.now();

	public Payment(Order order, String idempotencyKey, String cardLast4, Status status, String failReason, Instant paidAt) {
		this.order = order;
		this.idempotencyKey = idempotencyKey;
		this.amount = order.getTotalAmount();
		this.cardLast4 = cardLast4;
		this.status = status;
		this.failReason = failReason;
		this.paidAt = paidAt;
	}
}
