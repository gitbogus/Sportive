package com.sportive.admin;

import com.sportive.admin.AdminDtos.CreateProductRequest;
import com.sportive.admin.AdminDtos.Dashboard;
import com.sportive.admin.AdminDtos.DailySales;
import com.sportive.admin.AdminDtos.InventoryHistoryDto;
import com.sportive.admin.AdminDtos.MonthlySales;
import com.sportive.admin.AdminDtos.Sales;
import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.inventory.InventoryHistory;
import com.sportive.inventory.InventoryHistoryRepository;
import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import com.sportive.order.Order;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderMapper;
import com.sportive.order.OrderRepository;
import com.sportive.order.OrderStatus;
import com.sportive.product.CategoryService;
import com.sportive.product.Product;
import com.sportive.product.ProductDtos.AdminProductRow;
import com.sportive.product.ProductDtos.ProductSummary;
import com.sportive.product.ProductOption;
import com.sportive.product.ProductOptionRepository;
import com.sportive.product.ProductQueryDao;
import com.sportive.product.ProductRepository;
import com.sportive.security.AuthMember;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminService {

	private final AdminQueryDao queryDao;
	private final ProductQueryDao productQueryDao;
	private final ProductRepository productRepository;
	private final ProductOptionRepository optionRepository;
	private final InventoryHistoryRepository historyRepository;
	private final CategoryService categoryService;
	private final OrderRepository orderRepository;
	private final OrderMapper orderMapper;
	private final MemberRepository memberRepository;
	private final com.sportive.board.InquiryRepository inquiryRepository;
	private final com.sportive.restock.RestockService restockService;

	private final com.sportive.security.RefreshTokenService refreshTokenService;
	private final AuditLogService audit;

	public AdminService(AdminQueryDao queryDao, ProductQueryDao productQueryDao, ProductRepository productRepository,
			ProductOptionRepository optionRepository, InventoryHistoryRepository historyRepository, CategoryService categoryService,
			OrderRepository orderRepository, OrderMapper orderMapper, MemberRepository memberRepository,
			com.sportive.board.InquiryRepository inquiryRepository, com.sportive.restock.RestockService restockService,
			com.sportive.security.RefreshTokenService refreshTokenService, AuditLogService audit) {
		this.refreshTokenService = refreshTokenService;
		this.audit = audit;
		this.queryDao = queryDao;
		this.productQueryDao = productQueryDao;
		this.productRepository = productRepository;
		this.optionRepository = optionRepository;
		this.historyRepository = historyRepository;
		this.categoryService = categoryService;
		this.orderRepository = orderRepository;
		this.orderMapper = orderMapper;
		this.memberRepository = memberRepository;
		this.inquiryRepository = inquiryRepository;
		this.restockService = restockService;
	}

	// ── A-001 대시보드 ──

	@Transactional(readOnly = true)
	public Dashboard dashboard() {
		LocalDate today = Rules.today();
		List<DailySales> daily = queryDao.dailySales(today.minusDays(29), today);
		DailySales todayRow = daily.get(daily.size() - 1);
		return new Dashboard(
				productRepository.count(),
				productRepository.countByStatus(Product.Status.ON_SALE),
				queryDao.memberCount(),
				queryDao.newMembersOn(today),
				queryDao.ordersOn(today),
				todayRow.sales() - todayRow.refund(),
				ordersByIds(queryDao.recentOrderIds(10)),
				queryDao.lowStock(10),
				queryDao.lowStockCount(),
				daily,
				queryDao.countOrders(OrderStatus.PAID),
				inquiryRepository.countByStatus(com.sportive.board.Inquiry.Status.WAITING));
	}

	private List<OrderDto> ordersByIds(List<Long> ids) {
		Map<Long, Order> byId = orderRepository.findAllById(ids).stream().collect(Collectors.toMap(Order::getId, Function.identity()));
		return orderMapper.toDtos(ids.stream().map(byId::get).filter(o -> o != null).toList());
	}

	// ── A-002 상품 ──

	@Transactional(readOnly = true)
	public PageResponse<AdminProductRow> products(String q, Long categoryId, Product.Status status, Integer page) {
		ProductQueryDao.Filter f = new ProductQueryDao.Filter()
				.categories(categoryId == null ? null : categoryService.withDescendants(categoryId))
				.status(status)
				.keyword(q, true);
		return productQueryDao.adminPage(f, page);
	}

	public ProductSummary createProduct(AuthMember admin, CreateProductRequest req) {
		String name = Rules.trim(req.name());
		String code = Rules.trim(req.productCode());
		String brand = Rules.trim(req.brand());
		var options = req.options() == null ? List.<CreateProductRequest.OptionInput>of() : req.options();
		boolean subCategory = categoryService.find(req.categoryId()).map(c -> c.getDepth() == 2).orElse(false);
		Rules.Errors errors = Rules.errors()
				.require(!name.isEmpty() && name.length() <= 100, "name", "상품명을 입력해 주세요. (100자 이하)")
				.require(code.matches("^[A-Za-z0-9-]{1,30}$"), "productCode", "상품 코드는 영문·숫자·하이픈 30자 이하입니다.")
				.require(!brand.isEmpty() && brand.length() <= 50, "brand", "브랜드를 입력해 주세요.")
				.require(subCategory, "categoryId", "중분류 카테고리를 선택해 주세요.")
				.require(req.price() != null && req.price() > 0 && req.price() <= 100_000_000, "price", "판매 가격은 1원 이상의 정수입니다.")
				.require(req.status() != null, "status", "판매 상태를 선택해 주세요.")
				.require(!options.isEmpty() && options.size() <= 30, "options", "옵션을 1~30개 추가해 주세요.");
		Set<String> keys = new HashSet<>();
		for (int i = 0; i < options.size(); i++) {
			var o = options.get(i);
			String size = Rules.trim(o.size());
			String color = Rules.trim(o.color());
			errors.require(!size.isEmpty() && !color.isEmpty() && size.length() <= 20 && color.length() <= 20, "options[" + i + "]",
					"사이즈와 색상을 입력해 주세요.");
			errors.require(o.stock() != null && o.stock() >= 0, "options[" + i + "]", "재고는 0 이상의 정수입니다.");
			if (!keys.add(size + "|" + color)) {
				errors.check("options", "같은 사이즈·색상 옵션이 중복되었습니다.");
			}
		}
		errors.throwIfAny();
		if (productRepository.existsByProductCode(code)) {
			throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_PRODUCT_CODE", "이미 사용 중인 상품 코드입니다.",
					List.of(new ApiException.FieldError("productCode", "이미 사용 중인 상품 코드입니다.")));
		}
		Product p = new Product(code, name, brand, req.price(), req.categoryId(), req.status(), Rules.trim(req.description()));
		options.forEach(o -> p.addOption(o.size().trim(), o.color().trim(), o.stock()));
		productRepository.save(p);
		p.getOptions().forEach(o -> historyRepository.save(
				new InventoryHistory(o.getId(), o.getStock(), o.getStock(), InventoryHistory.Type.IN, null, "신규 등록", admin.loginId())));
		productRepository.flush();
		Map<String, Object> created = new LinkedHashMap<>();
		created.put("productCode", code);
		created.put("name", name);
		created.put("brand", brand);
		created.put("price", req.price());
		created.put("status", req.status());
		created.put("options", p.getOptions().stream().map(o -> o.displayName() + " · 재고 " + o.getStock()).toList());
		audit.record(admin, "PRODUCT_CREATE", TargetType.PRODUCT, p.getId(), "상품 등록: " + name + " (" + code + ")", null, created);
		return productQueryDao.findSummary(p.getId()).orElseThrow();
	}

	public void setProductStatus(AuthMember admin, Long productId, Product.Status status) {
		if (status == null) {
			throw ApiException.validation("판매 상태를 선택해 주세요.", "status", "필수");
		}
		Product p = productRepository.findById(productId).orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."));
		Product.Status before = p.getStatus();
		if (before == status) {
			return; // 바뀐 것이 없으면 기록하지 않는다
		}
		p.setStatus(status);
		audit.record(admin, "PRODUCT_STATUS", TargetType.PRODUCT, p.getId(), "판매 상태 변경: " + p.getName(), Map.of("status", before),
				Map.of("status", status));
	}

	// ── A-003 재고 ──

	@Transactional(readOnly = true)
	public PageResponse<AdminDtos.InventoryRow> inventory(String q, Boolean lowOnly, Integer page) {
		return queryDao.inventory(q, Boolean.TRUE.equals(lowOnly), page);
	}

	/** INV-002: 재고를 지정 수량으로 변경. 사유 필수, 이력 기록 */
	public void adjustStock(AuthMember admin, Long optionId, Integer quantity, String reason) {
		if (quantity == null || quantity < 0 || quantity > 1_000_000) {
			throw ApiException.validation("재고는 0 이상의 정수입니다.", "quantity", "0 미만 불가");
		}
		String why = Rules.trim(reason);
		if (why.isEmpty() || why.length() > 200) {
			throw ApiException.validation("변경 사유를 입력해 주세요.", "reason", "필수 (200자 이하)");
		}
		List<ProductOption> locked = optionRepository.lockAll(List.of(optionId));
		if (locked.isEmpty()) {
			throw ApiException.notFound("OPTION_NOT_FOUND", "옵션을 찾을 수 없습니다.");
		}
		ProductOption o = locked.get(0);
		int before = o.getStock();
		o.setStock(quantity);
		historyRepository.save(new InventoryHistory(optionId, quantity - before, quantity,
				quantity > before ? InventoryHistory.Type.IN : InventoryHistory.Type.ADJUST, null, why, admin.loginId()));
		if (before == 0 && quantity > 0) {
			restockService.onRestocked(optionId); // RST-002: 같은 트랜잭션에서 신청자 알림
		}
		audit.record(admin, "STOCK_ADJUST", TargetType.STOCK, optionId,
				"재고 변경: " + o.getProduct().getName() + " (" + o.displayName() + ") — " + why, Map.of("stock", before), Map.of("stock", quantity));
	}

	@Transactional(readOnly = true)
	public List<InventoryHistoryDto> inventoryHistory(Long optionId) {
		if (!optionRepository.existsById(optionId)) {
			throw ApiException.notFound("OPTION_NOT_FOUND", "옵션을 찾을 수 없습니다.");
		}
		return historyRepository.findByOptionIdOrderByIdDesc(optionId).stream().map(InventoryHistoryDto::from).toList();
	}

	// ── A-004 주문 ──

	@Transactional(readOnly = true)
	public PageResponse<OrderDto> orders(String keyword, LocalDate from, LocalDate to, OrderStatus status, Integer page) {
		AdminQueryDao.IdPage ids = queryDao.orderIds(keyword, from, to, status, page);
		return ids.slice().wrap(ordersByIds(ids.ids()));
	}

	// ── A-005 회원 ──

	@Transactional(readOnly = true)
	public PageResponse<AdminDtos.MemberRow> members(String keyword, LocalDate from, LocalDate to, Integer page) {
		return queryDao.members(keyword, from, to, page);
	}

	public void setMemberStatus(AuthMember admin, Long memberId, Member.Status status) {
		if (status == null) {
			throw ApiException.validation("변경할 상태를 선택해 주세요.", "status", "필수");
		}
		Member m = memberRepository.findById(memberId).orElseThrow(() -> ApiException.notFound("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다."));
		if (m.getId().equals(admin.memberId())) {
			throw ApiException.conflict("INVALID_MEMBER_STATUS", "본인 계정의 상태는 변경할 수 없습니다.");
		}
		Member.Status before = m.getStatus();
		if (before == status) {
			return;
		}
		m.setStatus(status);
		audit.record(admin, "MEMBER_STATUS", TargetType.MEMBER, m.getId(), "회원 상태 변경: " + m.getLoginId(), Map.of("status", before),
				Map.of("status", status));
		if (status != Member.Status.ACTIVE) {
			refreshTokenService.revokeAll(memberId); // 정지 · 탈퇴 처리된 회원은 토큰 갱신도 막는다
		}
	}

	// ── A-006 매출 ──

	@Transactional(readOnly = true)
	public Sales sales(LocalDate from, LocalDate to) {
		if (from == null || to == null) {
			throw ApiException.validation("조회 기간을 입력해 주세요.");
		}
		if (from.isAfter(to)) {
			throw ApiException.validation("시작일이 종료일보다 늦을 수 없습니다.", "from", "시작일 > 종료일");
		}
		if (ChronoUnit.DAYS.between(from, to) > 366) {
			throw ApiException.validation("조회 기간은 최대 1년입니다.", "to", "최대 366일");
		}
		List<DailySales> daily = queryDao.dailySales(from, to);
		Map<String, MonthlySales> monthly = new LinkedHashMap<>();
		for (DailySales d : daily) {
			String key = d.date().toString().substring(0, 7);
			MonthlySales m = monthly.getOrDefault(key, new MonthlySales(key, 0, 0, 0));
			monthly.put(key, new MonthlySales(key, m.orderCount() + d.orderCount(), m.sales() + d.sales(), m.refund() + d.refund()));
		}
		return new Sales(daily, List.copyOf(monthly.values()), queryDao.topProducts(from, to, 20),
				queryDao.salesByCategory(from, to).stream().sorted(Comparator.comparingLong(AdminDtos.CategorySales::amount).reversed()).toList());
	}
}
