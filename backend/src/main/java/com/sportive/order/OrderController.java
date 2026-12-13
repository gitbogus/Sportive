package com.sportive.order;

import com.sportive.order.OrderDtos.CreateOrderRequest;
import com.sportive.order.OrderDtos.OrderDetailResponse;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderDtos.PayRequest;
import com.sportive.order.OrderDtos.PaymentDto;
import com.sportive.order.OrderDtos.PreviewRequest;
import com.sportive.order.OrderDtos.PreviewResponse;
import com.sportive.security.AuthMember;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

	private final OrderService orderService;
	private final PaymentService paymentService;

	public OrderController(OrderService orderService, PaymentService paymentService) {
		this.orderService = orderService;
		this.paymentService = paymentService;
	}

	@PostMapping("/orders/preview")
	public PreviewResponse preview(@AuthenticationPrincipal AuthMember me, @RequestBody PreviewRequest req) {
		return orderService.preview(me.memberId(), req.lines(), req.memberCouponId(), req.pointToUse());
	}

	@PostMapping("/orders")
	public ResponseEntity<OrderDto> create(@AuthenticationPrincipal AuthMember me, @RequestBody CreateOrderRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(orderService.create(me.memberId(), req));
	}

	@GetMapping("/orders")
	public List<OrderDto> mine(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) OrderStatus status,
			@RequestParam(required = false) Integer months) {
		return orderService.mine(me.memberId(), status, months);
	}

	@GetMapping("/orders/{orderNo}")
	public OrderDetailResponse detail(@AuthenticationPrincipal AuthMember me, @PathVariable String orderNo) {
		return orderService.detail(me, orderNo);
	}

	@PostMapping("/orders/{orderNo}/cancel")
	public OrderDto cancel(@AuthenticationPrincipal AuthMember me, @PathVariable String orderNo) {
		return orderService.cancel(me, orderNo);
	}

	@PostMapping("/orders/{orderNo}/confirm")
	public OrderDto confirm(@AuthenticationPrincipal AuthMember me, @PathVariable String orderNo) {
		return orderService.confirm(me, orderNo);
	}

	@PostMapping("/payments")
	public PaymentDto pay(@AuthenticationPrincipal AuthMember me, @RequestHeader(name = "Idempotency-Key", required = false) String key,
			@RequestBody PayRequest req) {
		return paymentService.pay(me, req.orderNo(), req.cardNumber(), key);
	}
}
