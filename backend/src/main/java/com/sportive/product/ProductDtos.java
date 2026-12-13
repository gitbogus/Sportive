package com.sportive.product;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.Instant;
import java.util.List;

public final class ProductDtos {

	private ProductDtos() {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record CategoryDto(Long categoryId, Long parentId, String name, int depth, List<CategoryDto> children) {
	}

	public record ProductSummary(Long productId, String productCode, String name, String brand, int price, Long categoryId,
			Product.Status status, int salesCount, double avgRating, int reviewCount, Instant createdAt, boolean soldOut,
			String mainColor, int artIndex, int wishCount) {
	}

	/** 관리자 상품 목록 — 요약 + 총 재고·옵션 수 */
	public record AdminProductRow(@JsonUnwrapped ProductSummary summary, int totalStock, int optionCount) {
	}

	public record OptionDto(Long optionId, Long productId, String size, String color, int extraPrice, int stock) {
		public static OptionDto from(ProductOption o) {
			return new OptionDto(o.getId(), o.getProduct().getId(), o.getSize(), o.getColor(), o.getExtraPrice(), o.getStock());
		}
	}

	public record ProductDetail(@JsonUnwrapped ProductSummary summary, String description, List<OptionDto> options) {
	}

	/** 검색 자동완성 항목 (UX-001). BRAND 는 productId 가 없다 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Suggestion(String type, String text, Long productId, String brand) {
	}

	/** GET /products 검색 조건 (brand 는 쉼표로 구분) */
	public record ProductSearch(Long categoryId, String q, Integer minPrice, Integer maxPrice, String brand, Boolean excludeSoldOut,
			String sort, Integer page, Integer size) {
	}
}
