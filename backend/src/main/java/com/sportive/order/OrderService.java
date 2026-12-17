package com.sportive.order;

import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.cart.CartDtos.CartLine;
import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.coupon.CouponDtos.CouponOption;
import com.sportive.coupon.CouponService;
import com.sportive.inventory.StockService;
import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import com.sportive.order.OrderDtos.CreateOrderRequest;
import com.sportive.order.OrderDtos.LineRequest;
import com.sportive.order.OrderDtos.OrderDetailResponse;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderDtos.PaymentDto;
import com.sportive.order.OrderDtos.PreviewResponse;
import com.sportive.point.PointService;
import com.sportive.product.ProductOption;
import com.sportive.product.ProductOptionRepository;
import com.sportive.security.AuthMember;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderService {

	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final ProductOptionRepository optionRepository;
	private final MemberRepository memberRepository;
	private final StockService stockService;
	private final OrderMapper mapper;
	private final CouponService couponService;
	private final PointService pointService;
	private final EntityManager em;
	private final AuditLogService audit;

	public OrderService(OrderRepository orderRepository, PaymentRepository paymentRepository, ProductOptionRepository optionRepository,
			MemberRepository memberRepository, StockService stockService, OrderMapper mapper, CouponService couponService, PointService pointService,
			EntityManager em, AuditLogService audit) {
		this.audit = audit;
		this.orderRepository = orderRepository;
		this.paymentRepository = paymentRepository;
		this.optionRepository = optionRepository;
		this.memberRepository = memberRepository;
		this.stockService = stockService;
		this.mapper = mapper;
		this.couponService = couponService;
		this.pointService = pointService;
		this.em = em;
	}

	private static void validateLines(List<LineRequest> lines) {
		if (lines == null || lines.isEmpty()) {
			throw ApiException.validation("주문할 상품이 없습니다.", "lines", "1개 이상");
		}
		if (lines.size() > Rules.MAX_CART_LINES) {
			throw ApiException.validation("한 번에 최대 " + Rules.MAX_CART_LINES + "개 품목까지 주문할 수 있습니다.", "lines", "최대 50개");
		}
		Set<Long> seen = new HashSet<>();
		for (LineRequest l : lines) {
			if (l == null || l.optionId() == null || l.quantity() == null || l.quantity() < 1 || l.quantity() > Rules.MAX_CART_QTY) {
				throw ApiException.validation("주문 수량은 1~" + Rules.MAX_CART_QTY + "개입니다.", "lines", "수량 범위");
			}
			if (!seen.add(l.optionId())) {
				throw ApiException.validation("같은 옵션이 중복되었습니다.", "lines", "중복 옵션");
			}
		}
	}

	private Map<Long, ProductOption> options(List<LineRequest> lines) {
		return optionRepository.findWithProduct(lines.stream().map(LineRequest::optionId).toList()).stream()
				.collect(Collectors.toMap(ProductOption::getId, Function.identity()));
	}

	/**
	 * 주문서 금액 미리보기 — 구매 가능한 품목만 금액에 포함한다.
	 * memberCouponId 가 있으면 쓸 수 있을 때만 할인을 반영한다 (쓸 수 없으면 coupons[] 에 이유가 나온다).
	 * pointToUse 는 100원 단위로 내리고 사용 한도(BR-015)까지만 반영한다 — 주문 생성 때는 한도를 넘으면 오류.
	 */
	@Transactional(readOnly = true)
	public PreviewResponse preview(Long memberId, List<LineRequest> lines, Long memberCouponId, Integer pointToUse) {
		validateLines(lines);
		Map<Long, ProductOption> options = options(lines);
		List<CartLine> items = new java.util.ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			ProductOption o = options.get(lines.get(i).optionId());
			if (o != null) {
				items.add(CartLine.of((long) i, o, lines.get(i).quantity()));
			}
		}
		int itemsAmount = items.stream().filter(CartLine::available).mapToInt(CartLine::lineAmount).sum();
		int fee = Rules.shippingFee(itemsAmount);
		List<CouponOption> coupons = couponService.options(memberId, itemsAmount);
		CouponOption applied = memberCouponId == null ? null
				: coupons.stream().filter(c -> c.usable() && c.memberCouponId().equals(memberCouponId)).findFirst().orElse(null);
		int discount = applied == null ? 0 : applied.discount();
		int payable = itemsAmount + fee - discount;
		int balance = pointService.balance(memberId);
		int maxUsable = itemsAmount == 0 ? 0 : PointService.maxUsable(balance, payable);
		int requested = pointToUse == null || pointToUse < 0 ? 0 : pointToUse / PointService.USE_UNIT * PointService.USE_UNIT;
		int pointUsed = Math.min(requested, maxUsable);
		int toFree = itemsAmount == 0 ? Rules.FREE_SHIPPING_THRESHOLD : Math.max(0, Rules.FREE_SHIPPING_THRESHOLD - itemsAmount);
		return new PreviewResponse(items, itemsAmount, fee, discount, applied == null ? null : applied.memberCouponId(), pointUsed,
				payable - pointUsed, balance, maxUsable, PointService.purchaseEarn(itemsAmount, discount, pointUsed), Rules.FREE_SHIPPING_THRESHOLD,
				toFree, coupons);
	}

	/** ORD-001: 주문 생성(ORDERED). 재고는 결제 시점에 차감한다 (BR-001). */
	public OrderDto create(Long memberId, CreateOrderRequest req) {
		Rules.errors()
				.check("receiverName", Rules.koreanName(req.receiverName()))
				.check("receiverPhone", Rules.phone(req.receiverPhone()))
				.check("zipcode", Rules.zipcode(req.zipcode()))
				.check("address1", Rules.required("주소", req.address1()))
				.require(Rules.trim(req.address1()).length() <= 200 && Rules.trim(req.address2()).length() <= 200, "address2", "주소는 200자 이하입니다.")
				.throwIfAny();
		validateLines(req.lines());

		Member member = memberRepository.getReferenceById(memberId);
		Map<Long, ProductOption> options = options(req.lines());
		Instant now = Instant.now();
		String address = ("(" + req.zipcode() + ") " + req.address1().trim() + " " + Rules.trim(req.address2())).trim();
		Order order = new Order(orderRepository.nextId(), member, req.receiverName().trim(), req.receiverPhone(), address,
				Boolean.TRUE.equals(req.fromCart()), now);
		for (LineRequest l : req.lines()) {
			ProductOption o = options.get(l.optionId());
			if (o == null) {
				throw ApiException.notFound("OPTION_NOT_FOUND", "상품 옵션을 찾을 수 없습니다.");
			}
			CartLine line = CartLine.of(null, o, l.quantity());
			if (!line.available()) {
				throw "판매 종료".equals(line.unavailableReason())
						? ApiException.conflict("PRODUCT_NOT_ON_SALE", "판매가 종료된 상품이 포함되어 있습니다: " + line.productName())
						: ApiException.conflict("OUT_OF_STOCK", "재고가 부족한 상품이 있습니다: " + line.productName() + " (" + line.optionName() + ")");
			}
			order.addItem(new OrderItem(o.getProduct().getId(), o.getId(), line.productName(), line.optionName(), line.unitPrice(), l.quantity()));
		}
		order.calculateAmounts();
		if (req.memberCouponId() != null) {
			var applied = couponService.validateForOrder(memberId, req.memberCouponId(), order.getItemsAmount());
			order.applyCoupon(req.memberCouponId(), applied.memberCoupon().getCoupon().getName(), applied.discount());
		}
		order.applyPoint(pointService.validateForOrder(memberId, req.pointToUse(), order.getTotalAmount()));
		em.persist(order);
		return mapper.toDto(order);
	}

	/** 본인 주문만 (관리자는 전체) — 없으면 404, 남의 주문이면 403 */
	public Order findOwn(AuthMember me, String orderNo) {
		Order o = orderRepository.findByOrderNo(orderNo).orElseThrow(OrderService::notFound);
		if (!o.getMember().getId().equals(me.memberId()) && !me.isAdmin()) {
			throw ApiException.forbidden("본인의 주문만 조회할 수 있습니다.");
		}
		return o;
	}

	private Order lockOwn(AuthMember me, String orderNo) {
		findOwn(me, orderNo);
		return orderRepository.lockByOrderNo(orderNo).orElseThrow(OrderService::notFound);
	}

	@Transactional(readOnly = true)
	public List<OrderDto> mine(Long memberId, OrderStatus status, Integer months) {
		Instant since = months == null || months <= 0 ? Instant.EPOCH : Instant.now().minus(Duration.ofDays(30L * months));
		return mapper.toDtos(orderRepository.findMine(memberId, status, since));
	}

	@Transactional(readOnly = true)
	public OrderDetailResponse detail(AuthMember me, String orderNo) {
		Order o = findOwn(me, orderNo);
		List<Payment> payments = paymentRepository.findByOrderIdOrderByIdAsc(o.getId());
		Payment payment = payments.stream().filter(p -> p.getStatus() != Payment.Status.FAILED).findFirst()
				.orElse(payments.isEmpty() ? null : payments.get(payments.size() - 1));
		return new OrderDetailResponse(mapper.toDto(o), payment == null ? null : PaymentDto.from(payment));
	}

	/** BR-002: 결제 전(ORDERED·PAYMENT_FAILED)은 주문 취소, PAID·PREPARING 은 환불(재고 복원) */
	public OrderDto cancel(AuthMember me, String orderNo) {
		Order o = lockOwn(me, orderNo);
		switch (o.getStatus()) {
			case ORDERED, PAYMENT_FAILED -> o.changeStatus(OrderStatus.CANCELLED, me.loginId());
			case PAID, PREPARING -> refund(o, me.loginId());
			default -> throw ApiException.conflict("INVALID_ORDER_STATUS", "현재 주문 상태에서는 취소할 수 없습니다.");
		}
		return mapper.toDto(o);
	}

	public OrderDto confirm(AuthMember me, String orderNo) {
		Order o = lockOwn(me, orderNo);
		if (o.getStatus() != OrderStatus.DELIVERED) {
			throw ApiException.conflict("INVALID_ORDER_STATUS", "배송 완료된 주문만 구매 확정할 수 있습니다.");
		}
		o.changeStatus(OrderStatus.CONFIRMED, me.loginId());
		pointService.earnForPurchase(o, me.loginId()); // PNT-001 · BR-020
		return mapper.toDto(o);
	}

	/** 환불: 재고 복원 + 쿠폰 복구(CPN-008) + 적립금 복구(PNT-007) + 성공 결제를 취소 상태로. 반품 완료(CLM-003)도 같은 처리 */
	public void refund(Order o, String by) {
		stockService.restore(o, by);
		couponService.restoreForRefund(o);
		pointService.restoreForRefund(o, by);
		paymentRepository.findByOrderIdOrderByIdAsc(o.getId()).stream()
				.filter(p -> p.getStatus() == Payment.Status.SUCCESS)
				.forEach(p -> p.setStatus(Payment.Status.CANCELLED));
		o.changeStatus(OrderStatus.REFUNDED, by);
	}

	/** 관리자 상태 변경 — 2-5 전이표 밖의 변경은 거부 */
	public OrderDto adminChangeStatus(AuthMember admin, String orderNo, OrderStatus to) {
		if (to == null) {
			throw ApiException.validation("변경할 상태를 선택해 주세요.", "status", "필수");
		}
		Order o = orderRepository.lockByOrderNo(orderNo).orElseThrow(OrderService::notFound);
		if (!o.getStatus().adminCanChangeTo(to)) {
			throw ApiException.conflict("INVALID_ORDER_STATUS", "허용되지 않는 주문 상태 변경입니다.");
		}
		OrderStatus before = o.getStatus();
		if (to == OrderStatus.REFUNDED) {
			refund(o, admin.loginId());
		} else {
			if (to == OrderStatus.PREPARING) {
				o.setTrackingNo(Order.trackingNoOf(o.getId()));
			}
			o.changeStatus(to, admin.loginId());
		}
		audit.record(admin, "ORDER_STATUS", TargetType.ORDER, o.getOrderNo(), "주문 상태 변경: " + o.getOrderNo(), java.util.Map.of("status", before),
				java.util.Map.of("status", to));
		return mapper.toDto(o);
	}

	static ApiException notFound() {
		return ApiException.notFound("ORDER_NOT_FOUND", "주문을 찾을 수 없습니다.");
	}
}
