package com.sportive.product;

import com.sportive.common.PageResponse;
import com.sportive.product.ProductDtos.CategoryDto;
import com.sportive.product.ProductDtos.ProductDetail;
import com.sportive.product.ProductDtos.ProductSearch;
import com.sportive.product.ProductDtos.ProductSummary;
import com.sportive.review.ReviewDtos.ProductReviews;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProductController {

	private final ProductService productService;
	private final CategoryService categoryService;

	public ProductController(ProductService productService, CategoryService categoryService) {
		this.productService = productService;
		this.categoryService = categoryService;
	}

	@GetMapping("/categories")
	public List<CategoryDto> categories() {
		return categoryService.tree();
	}

	@GetMapping("/brands")
	public List<String> brands() {
		return productService.brands();
	}

	@GetMapping("/products")
	public PageResponse<ProductSummary> list(@ModelAttribute ProductSearch search) {
		return productService.search(search);
	}

	@GetMapping("/products/suggest")
	public List<ProductDtos.Suggestion> suggest(@RequestParam(required = false) String q) {
		return productService.suggest(q);
	}

	/** RCV-002 최근 본 상품: ids=3,1,2 → 그 순서대로 판매 중인 상품만 (최대 20개) */
	@GetMapping("/products/batch")
	public List<ProductSummary> batch(@RequestParam(required = false) List<Long> ids) {
		return productService.onSaleByIds(ids);
	}

	@GetMapping("/products/{productId}")
	public ProductDetail detail(@PathVariable Long productId) {
		return productService.detail(productId);
	}

	@GetMapping("/products/{productId}/reviews")
	public ProductReviews reviews(@PathVariable Long productId, @RequestParam(defaultValue = "latest") String sort) {
		return productService.reviews(productId, sort);
	}
}
