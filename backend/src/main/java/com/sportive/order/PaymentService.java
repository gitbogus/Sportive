package com.sportive.order;

import com.sportive.cart.CartItemRepository;
import com.sportive.common.ApiException;
import com.sportive.coupon.CouponService;
import com.sportive.coupon.MemberCoupon;
import com.sportive.inventory.StockService;
import com.sportive.order.OrderDtos.PaymentDto;
import com.sportive.point.PointService;
import com.sportive.security.AuthMember;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가상 결제 (기획서 2-6).
 * 테스트 카드: 1111 성공 · 2222 승인 거절 · 3333 5초 지연 후 성공 · 그 외 INVALID_CARD
 * - PAY-006: 같은 Idempotency-Key 로 다시 요청하면 처음 결과를 그대로 돌려준다.
 * - BR-001: 결제 성공 처리와 재고 차감은 한 트랜잭션. 재고가 부족하면 결제 실패(OUT_OF_STOCK).
 * - BR-017: 쿠폰 · 적립금은 결제 시점에 다시 검증하고(쓸 수 없으면 카드 승인 없이 COUPON_UNAVAILABLE), 성공 트랜잭션에서 사용 처리한다.
 * 실패도 기록으로 남겨야 하므로 트랜잭션은 커밋하고, 오류 응답은 트랜잭션 밖에서 던진다.
 */
@Service
public class PaymentService {

	private static final Set<String> TEST_CARDS = Set.of("1111", "2222", "3333");
	private static final long SLOW_CARD_DELAY_MS = 5_000;

	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final CartItemRepository cartItemRepository;
	private final StockService stockService;
	private final OrderService orderService;
	private final CouponService couponService;
	private final PointService pointService;
	private final TransactionTemplate tx;

	public PaymentService(OrderRepository orderRepository, PaymentRepository paymentRepository, CartItemRepository cartItemRepository,
			StockService stockService, OrderService orderService, CouponService couponService, PointService pointService,
			PlatformTransactionManager txManager) {
		this.orderRepository = orderRepository;
		this.paymentRepository = paymentRepository;
		this.cartItemRepository = cartItemRepository;
		this.stockService = stockService;
		this.orderService = orderService;
		this.couponService = couponService;
		this.pointService = pointService;
		this.tx = new TransactionTemplate(txManager);
	}

	private record Outcome(PaymentDto payment, String failReason) {
	}

	private static final String COUPON_UNAVAILABLE = "COUPON_UNAVAILABLE";
	private static final String POINT_INSUFFICIENT = "POINT_INSUFFICIENT";

	public PaymentDto pay(AuthMember me, String orderNo, String cardNumber, String idempotencyKey) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 64) {
			throw ApiException.validation("Idempotency-Key 헤더가 필요합니다. (64자 이하)");
		}
		if (orderNo == null || orderNo.isBlank()) {
			throw ApiException.validation("주문번호가 필요합니다.", "orderNo", "필수");
		}
		// 이미 처리된 키면 카드 검증·지연 없이 같은 결과
		Outcome replay = tx.execute(s -> paymentRepository.findByIdempotencyKey(idempotencyKey).map(p -> replay(p, orderNo)).orElse(null));
		if (replay != null) {
			return unwrap(replay);
		}
		tx.executeWithoutResult(s -> orderService.findOwn(me, orderNo));
		if (cardNumber == null || !cardNumber.matches("^\\d{4}$") || !TEST_CARDS.contains(cardNumber)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CARD", "유효하지 않은 카드번호입니다. 테스트 카드번호를 입력해 주세요.",
					List.of(new ApiException.FieldError("cardNumber", "테스트 카드번호(1111/2222/3333)만 사용할 수 있습니다.")));
		}
		if ("3333".equals(cardNumber)) {
			sleep(SLOW_CARD_DELAY_MS);
		}
		return unwrap(tx.execute(s -> process(me, orderNo, cardNumber, idempotencyKey)));
	}

	private Outcome process(AuthMember me, String orderNo, String cardNumber, String key) {
		// 주문 행을 잠가 같은 주문에 대한 동시 결제를 직렬화한다
		Order order = orderRepository.lockByOrderNo(orderNo).orElseThrow(OrderService::notFound);
		var existing = paymentRepository.findByIdempotencyKey(key);
		if (existing.isPresent()) {
			return replay(existing.get(), orderNo);
		}
		boolean payable = order.getStatus() == OrderStatus.ORDERED || order.getStatus() == OrderStatus.PAYMENT_FAILED;
		if (!payable || paymentRepository.existsByOrderIdAndStatus(order.getId(), Payment.Status.SUCCESS)) {
			throw ApiException.conflict("ALREADY_PAID", "이미 결제되었거나 결제할 수 없는 주문입니다.");
		}

		String failReason = null;
		MemberCoupon.Unusable couponProblem = couponService.checkForPayment(order);
		if (couponProblem != null) {
			failReason = COUPON_UNAVAILABLE; // 카드 승인 전에 막는다
		} else if (!pointService.checkForPayment(order)) {
			failReason = POINT_INSUFFICIENT; // BR-017: 적립금 잔액이 주문 뒤에 줄었으면 카드 승인 전에 막는다
		} else if ("2222".equals(cardNumber)) {
			failReason = "CARD_DECLINED";
		} else if (!stockService.tryDeduct(order, me.loginId())) {
			failReason = "OUT_OF_STOCK";
		}

		Instant now = Instant.now();
		if (failReason != null) {
			Payment p = paymentRepository.save(new Payment(order, key, cardNumber, Payment.Status.FAILED, failReason, now));
			if (order.getStatus() == OrderStatus.ORDERED) {
				order.changeStatus(OrderStatus.PAYMENT_FAILED, "SYSTEM", now);
			}
			return new Outcome(PaymentDto.from(p), failReason);
		}

		Payment p = paymentRepository.save(new Payment(order, key, cardNumber, Payment.Status.SUCCESS, null, now));
		couponService.useForPayment(order, now);
		pointService.useForPayment(order, now);
		order.changeStatus(OrderStatus.PAID, "SYSTEM", now);
		if (order.isFromCart()) {
			cartItemRepository.deleteByOptionIds(order.getMember().getId(), order.getItems().stream().map(OrderItem::getOptionId).toList());
		}
		return new Outcome(PaymentDto.from(p), null);
	}

	private static Outcome replay(Payment p, String orderNo) {
		if (!p.getOrder().getOrderNo().equals(orderNo)) {
			throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED", "이미 다른 주문에 사용된 결제 요청 키입니다.");
		}
		return new Outcome(PaymentDto.from(p), p.getStatus() == Payment.Status.FAILED ? p.getFailReason() : null);
	}

	private static PaymentDto unwrap(Outcome o) {
		if (o.failReason() == null) {
			return o.payment();
		}
		if (COUPON_UNAVAILABLE.equals(o.failReason())) {
			throw ApiException.conflict(COUPON_UNAVAILABLE, "적용한 쿠폰을 더 이상 사용할 수 없어 결제가 실패했습니다. 쿠폰을 다시 선택해 주문해 주세요.");
		}
		if (POINT_INSUFFICIENT.equals(o.failReason())) {
			throw ApiException.conflict(POINT_INSUFFICIENT, "보유 적립금이 부족해 결제가 실패했습니다. 적립금 사용 금액을 다시 입력해 주문해 주세요.");
		}
		if ("OUT_OF_STOCK".equals(o.failReason())) {
			throw ApiException.conflict("OUT_OF_STOCK", "결제 시점에 재고가 부족하여 결제가 실패했습니다.");
		}
		throw new ApiException(HttpStatus.valueOf(422), "CARD_DECLINED", "카드 승인이 거절되었습니다. 다른 카드로 다시 시도해 주세요.");
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
