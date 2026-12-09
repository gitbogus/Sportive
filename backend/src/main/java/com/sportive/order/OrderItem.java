package com.sportive.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 주문 시점의 상품명·옵션명·단가를 스냅샷으로 저장한다. */
@Entity
@Table(name = "order_item")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "order_item_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "order_id")
	private Order order;

	private Long productId;
	private Long optionId;
	private String productName;
	private String optionName;
	private int unitPrice;
	private int quantity;
	private int lineAmount;

	public OrderItem(Long productId, Long optionId, String productName, String optionName, int unitPrice, int quantity) {
		this.productId = productId;
		this.optionId = optionId;
		this.productName = productName;
		this.optionName = optionName;
		this.unitPrice = unitPrice;
		this.quantity = quantity;
		this.lineAmount = unitPrice * quantity;
	}
}
