package com.sportive.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "inventory_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryHistory {

	public enum Type {
		IN, ORDER, CANCEL, ADJUST
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "history_id")
	private Long id;

	private Long optionId;
	private int changeQty;
	private int afterQty;

	@Enumerated(EnumType.STRING)
	private Type type;

	private String orderNo;
	private String reason;
	private String createdBy;
	private Instant createdAt = Instant.now();

	public InventoryHistory(Long optionId, int changeQty, int afterQty, Type type, String orderNo, String reason, String createdBy) {
		this.optionId = optionId;
		this.changeQty = changeQty;
		this.afterQty = afterQty;
		this.type = type;
		this.orderNo = orderNo;
		this.reason = reason;
		this.createdBy = createdBy;
	}
}
