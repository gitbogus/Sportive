package com.sportive.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 카테고리는 마이그레이션(V1)으로 넣는 고정 마스터 데이터다. */
@Entity
@Table(name = "category")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category {

	@Id
	@Column(name = "category_id")
	private Long id;

	private Long parentId;
	private String name;
	private int depth;
	private int sortOrder;

	/** 대분류면 자신, 중분류면 부모 */
	public Long rootId() {
		return parentId == null ? id : parentId;
	}
}
