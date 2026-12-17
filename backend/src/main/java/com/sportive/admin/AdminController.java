package com.sportive.admin;

import com.sportive.admin.AdminDtos.AdjustStockRequest;
import com.sportive.admin.AdminDtos.CreateProductRequest;
import com.sportive.admin.AdminDtos.Dashboard;
import com.sportive.admin.AdminDtos.InventoryHistoryDto;
import com.sportive.admin.AdminDtos.InventoryRow;
import com.sportive.admin.AdminDtos.MemberRow;
import com.sportive.admin.AdminDtos.MemberStatusRequest;
import com.sportive.admin.AdminDtos.ProductStatusRequest;
import com.sportive.admin.AdminDtos.Sales;
import com.sportive.board.BoardDtos.AnswerRequest;
import com.sportive.board.BoardDtos.InquiryDto;
import com.sportive.board.BoardDtos.NoticeDto;
import com.sportive.board.BoardDtos.NoticeRequest;
import com.sportive.board.BoardService;
import com.sportive.board.Inquiry;
import com.sportive.common.PageResponse;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderDtos.StatusRequest;
import com.sportive.order.OrderService;
import com.sportive.order.OrderStatus;
import com.sportive.product.Product;
import com.sportive.product.ProductDtos.AdminProductRow;
import com.sportive.product.ProductDtos.ProductSummary;
import com.sportive.review.ReviewDtos.HiddenRequest;
import com.sportive.review.ReviewDtos.ReviewDto;
import com.sportive.review.ReviewService;
import com.sportive.security.AuthMember;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** /admin/** 는 SecurityConfig 에서 ADMIN 권한만 허용한다. */
@RestController
@RequestMapping("/admin")
public class AdminController {

	private final AdminService adminService;
	private final OrderService orderService;
	private final BulkOrderStatusService bulkOrderStatusService;
	private final BoardService boardService;
	private final ReviewService reviewService;

	public AdminController(AdminService adminService, OrderService orderService, BoardService boardService, ReviewService reviewService,
			BulkOrderStatusService bulkOrderStatusService) {
		this.adminService = adminService;
		this.bulkOrderStatusService = bulkOrderStatusService;
		this.orderService = orderService;
		this.boardService = boardService;
		this.reviewService = reviewService;
	}

	@GetMapping("/dashboard")
	public Dashboard dashboard() {
		return adminService.dashboard();
	}

	// ── 상품 ──

	@GetMapping("/products")
	public PageResponse<AdminProductRow> products(@RequestParam(required = false) String q, @RequestParam(required = false) Long categoryId,
			@RequestParam(required = false) Product.Status status, @RequestParam(required = false) Integer page) {
		return adminService.products(q, categoryId, status, page);
	}

	@PostMapping("/products")
	public ResponseEntity<ProductSummary> createProduct(@AuthenticationPrincipal AuthMember admin, @RequestBody CreateProductRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createProduct(admin, req));
	}

	@PatchMapping("/products/{productId}")
	public ResponseEntity<Void> setProductStatus(@AuthenticationPrincipal AuthMember admin, @PathVariable Long productId,
			@RequestBody ProductStatusRequest req) {
		adminService.setProductStatus(admin, productId, req.status());
		return ResponseEntity.noContent().build();
	}

	// ── 재고 ──

	@GetMapping("/inventory")
	public PageResponse<InventoryRow> inventory(@RequestParam(required = false) String q, @RequestParam(required = false) Boolean lowOnly,
			@RequestParam(required = false) Integer page) {
		return adminService.inventory(q, lowOnly, page);
	}

	@PatchMapping("/inventory/{optionId}")
	public ResponseEntity<Void> adjustStock(@AuthenticationPrincipal AuthMember admin, @PathVariable Long optionId,
			@RequestBody AdjustStockRequest req) {
		adminService.adjustStock(admin, optionId, req.quantity(), req.reason());
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/inventory/{optionId}/history")
	public List<InventoryHistoryDto> inventoryHistory(@PathVariable Long optionId) {
		return adminService.inventoryHistory(optionId);
	}

	// ── 주문 ──

	@GetMapping("/orders")
	public PageResponse<OrderDto> orders(@RequestParam(required = false) String keyword,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) OrderStatus status, @RequestParam(required = false) Integer page) {
		return adminService.orders(keyword, from, to, status, page);
	}

	/** UX-101: 배송 상태 일괄 변경 — 전이 불가 주문은 건너뛰고 결과 요약 */
	@PatchMapping("/orders/status")
	public BulkOrderStatusService.BulkStatusResult changeOrderStatusBulk(@AuthenticationPrincipal AuthMember admin,
			@RequestBody BulkOrderStatusService.BulkStatusRequest req) {
		return bulkOrderStatusService.change(admin, req);
	}

	@PatchMapping("/orders/{orderNo}/status")
	public OrderDto changeOrderStatus(@AuthenticationPrincipal AuthMember admin, @PathVariable String orderNo, @RequestBody StatusRequest req) {
		return orderService.adminChangeStatus(admin, orderNo, req.status());
	}

	// ── 회원 ──

	@GetMapping("/members")
	public PageResponse<MemberRow> members(@RequestParam(required = false) String keyword,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) Integer page) {
		return adminService.members(keyword, from, to, page);
	}

	@PatchMapping("/members/{memberId}/status")
	public ResponseEntity<Void> setMemberStatus(@AuthenticationPrincipal AuthMember admin, @PathVariable Long memberId,
			@RequestBody MemberStatusRequest req) {
		adminService.setMemberStatus(admin, memberId, req.status());
		return ResponseEntity.noContent().build();
	}

	// ── 매출 ──

	@GetMapping("/sales")
	public Sales sales(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return adminService.sales(from, to);
	}

	// ── 게시판 ──

	@GetMapping("/inquiries")
	public List<InquiryDto> inquiries(@RequestParam(required = false) Inquiry.Type type) {
		return boardService.adminInquiries(type);
	}

	@PatchMapping("/inquiries/{inquiryId}/answer")
	public ResponseEntity<Void> answer(@PathVariable Long inquiryId, @RequestBody AnswerRequest req) {
		boardService.answer(inquiryId, req.answer());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/notices")
	public ResponseEntity<NoticeDto> createNotice(@RequestBody NoticeRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(boardService.createNotice(req));
	}

	@PatchMapping("/notices/{noticeId}")
	public NoticeDto updateNotice(@PathVariable Long noticeId, @RequestBody NoticeRequest req) {
		return boardService.updateNotice(noticeId, req);
	}

	@DeleteMapping("/notices/{noticeId}")
	public ResponseEntity<Void> deleteNotice(@PathVariable Long noticeId) {
		boardService.deleteNotice(noticeId);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/reviews")
	public List<ReviewDto> reviews(@RequestParam(required = false) String keyword) {
		return reviewService.adminSearch(keyword);
	}

	@PatchMapping("/reviews/{reviewId}")
	public ResponseEntity<Void> setReviewHidden(@PathVariable Long reviewId, @RequestBody HiddenRequest req) {
		reviewService.setHidden(reviewId, req.isHidden());
		return ResponseEntity.noContent().build();
	}
}
