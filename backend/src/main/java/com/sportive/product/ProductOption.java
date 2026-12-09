package com.sportive.product;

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

@Entity
@Table(name = "product_option")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductOption {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "option_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "product_id")
	private Product product;

	private String size;
	private String color;
	private int extraPrice;
	private int stock;

	ProductOption(Product product, String size, String color, int stock) {
		this.product = product;
		this.size = size;
		this.color = color;
		this.stock = stock;
	}

	/** 화면 표시용 옵션명 "색상 / 사이즈" */
	public String displayName() {
		return color + " / " + size;
	}

	public int unitPrice() {
		return product.getPrice() + extraPrice;
	}
}
