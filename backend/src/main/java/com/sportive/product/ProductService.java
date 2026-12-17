package com.sportive.product;

import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.product.ProductDtos.OptionDto;
import com.sportive.product.ProductDtos.ProductDetail;
import com.sportive.product.ProductDtos.ProductSearch;
import com.sportive.product.ProductDtos.ProductSummary;
import com.sportive.review.ReviewDtos.ProductReviews;
import com.sportive.review.ReviewDtos.ReviewDto;
import com.sportive.review.ReviewRepository;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {

	private final ProductRepository productRepository;
	private final ProductQueryDao queryDao;
	private final CategoryService categoryService;
	private final ReviewRepository reviewRepository;

	public ProductService(ProductRepository productRepository, ProductQueryDao queryDao, CategoryService categoryService,
			ReviewRepository reviewRepository) {
		this.productRepository = productRepository;
		this.queryDao = queryDao;
		this.categoryService = categoryService;
		this.reviewRepository = reviewRepository;
	}

	/** UX-001: 2자 미만이면 빈 목록 (오류 대신 — 입력 중 계속 호출되므로) */
	public List<ProductDtos.Suggestion> suggest(String q) {
		String keyword = q == null ? "" : q.trim();
		if (keyword.length() < 2 || keyword.length() > 50) {
			return List.of();
		}
		return queryDao.suggest(keyword, 8);
	}

	/** 최근 본 상품 (RCV-002): 요청한 순서대로, 판매 중인 상품만. 최대 20개 */
	public List<ProductSummary> onSaleByIds(List<Long> ids) {
		List<Long> wanted = ids == null ? List.of() : ids.stream().filter(java.util.Objects::nonNull).distinct().limit(MAX_BATCH).toList();
		java.util.Map<Long, ProductSummary> found = new java.util.HashMap<>();
		queryDao.summaries(wanted).stream().filter(p -> p.status() == Product.Status.ON_SALE).forEach(p -> found.put(p.productId(), p));
		return wanted.stream().map(found::get).filter(java.util.Objects::nonNull).toList();
	}

	public static final int MAX_BATCH = 20;

	public List<String> brands() {
		return productRepository.findBrands();
	}

	/** PRD-001~006: 판매중 상품만, 검색어 2자 이상, 가격 범위 검증 */
	public PageResponse<ProductSummary> search(ProductSearch s) {
		String keyword = s.q() == null ? "" : s.q().trim();
		if (!keyword.isEmpty() && keyword.length() < 2) {
			throw ApiException.validation("검색어는 2자 이상 입력해 주세요.", "q", "2자 이상");
		}
		if (keyword.length() > 50) {
			throw ApiException.validation("검색어는 50자 이하로 입력해 주세요.", "q", "50자 이하");
		}
		if ((s.minPrice() != null && s.minPrice() < 0) || (s.maxPrice() != null && s.maxPrice() < 0)) {
			throw ApiException.validation("가격은 0 이상이어야 합니다.", "minPrice", "0 이상");
		}
		if (s.minPrice() != null && s.maxPrice() != null && s.minPrice() > s.maxPrice()) {
			throw ApiException.validation("최소 가격이 최대 가격보다 클 수 없습니다.", "minPrice", "최소 > 최대");
		}
		List<String> brands = s.brand() == null ? List.of()
				: Arrays.stream(s.brand().split(",")).map(String::trim).filter(b -> !b.isEmpty()).toList();
		ProductQueryDao.Filter f = new ProductQueryDao.Filter()
				.onSaleOnly()
				.categories(s.categoryId() == null ? null : categoryService.withDescendants(s.categoryId()))
				.keyword(keyword, false)
				.priceBetween(s.minPrice(), s.maxPrice())
				.brands(brands)
				.excludeSoldOut(Boolean.TRUE.equals(s.excludeSoldOut()));
		return queryDao.page(f, s.sort(), s.page(), s.size(), 20);
	}

	public ProductDetail detail(Long productId) {
		Product p = productRepository.findById(productId).orElseThrow(ProductService::notFound);
		ProductSummary summary = queryDao.findSummary(productId).orElseThrow(ProductService::notFound);
		return new ProductDetail(summary, p.getDescription(), p.getOptions().stream().map(OptionDto::from).toList());
	}

	/** 공개 리뷰 목록 — 작성자 아이디는 앞 2자만 노출 */
	public ProductReviews reviews(Long productId, String sort) {
		ProductSummary summary = queryDao.findSummary(productId).orElseThrow(ProductService::notFound);
		Comparator<ReviewDto> latest = Comparator.comparing(ReviewDto::createdAt).reversed();
		Comparator<ReviewDto> order = "rating".equals(sort)
				? Comparator.comparingInt(ReviewDto::rating).reversed().thenComparing(latest)
				: latest;
		List<ReviewDto> all = reviewRepository.findVisibleByProduct(productId).stream()
				.map(r -> ReviewDto.from(r, null).masked())
				.sorted(order)
				.toList();
		List<ProductReviews.Distribution> distribution = List.of(5, 4, 3, 2, 1).stream()
				.map(score -> new ProductReviews.Distribution(score, (int) all.stream().filter(r -> r.rating() == score).count()))
				.toList();
		return new ProductReviews(summary.reviewCount(), summary.avgRating(), distribution, all);
	}

	static ApiException notFound() {
		return ApiException.notFound("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다.");
	}
}
