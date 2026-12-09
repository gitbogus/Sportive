package com.sportive.product;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Formula;

@Entity
@Table(name = "product")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

	public enum Status {
		ON_SALE, STOPPED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "product_id")
	private Long id;

	private String productCode;
	private String name;
	private String brand;
	private int price;
	private Long categoryId;

	@Enumerated(EnumType.STRING)
	private Status status = Status.ON_SALE;

	/** 판매량 (결제 성공 시 +, 환불 시 −). 인기순 정렬에 사용 */
	private int salesCount;
	private String description = "";
	private Instant createdAt = Instant.now();

	/** 같은 카테고리 안에서의 등록 순번(0부터) — 상품 이미지가 서로 겹치지 않게 고르는 데 쓴다 */
	@Formula(ProductQueryDao.ART_INDEX_FORMULA)
	@Setter(AccessLevel.NONE)
	private Integer artIndex;

	@OneToMany(mappedBy = "product", cascade = CascadeType.PERSIST)
	@OrderBy("id")
	private List<ProductOption> options = new ArrayList<>();

	public Product(String productCode, String name, String brand, int price, Long categoryId, Status status, String description) {
		this.productCode = productCode;
		this.name = name;
		this.brand = brand;
		this.price = price;
		this.categoryId = categoryId;
		this.status = status;
		this.description = description == null ? "" : description;
	}

	public ProductOption addOption(String size, String color, int stock) {
		ProductOption o = new ProductOption(this, size, color, stock);
		options.add(o);
		return o;
	}
}
