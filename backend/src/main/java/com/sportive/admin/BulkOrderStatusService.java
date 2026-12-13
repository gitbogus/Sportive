package com.sportive.admin;

import com.sportive.common.ApiException;
import com.sportive.order.OrderService;
import com.sportive.order.OrderStatus;
import com.sportive.security.AuthMember;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 배송 상태 일괄 변경 (UX-101, DLV-006).
 * 주문마다 OrderService.adminChangeStatus 를 따로 호출해 주문별 트랜잭션으로 처리한다.
 * 전이할 수 없는 주문은 건너뛰고 사유를 모아 돌려준다 — 한 건이 실패해도 나머지는 반영된다.
 */
@Service
public class BulkOrderStatusService {

	public static final int MAX_ORDERS = 100;
	private static final Set<OrderStatus> ALLOWED = EnumSet.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED);

	public record BulkStatusRequest(List<String> orderNos, OrderStatus status) {
	}

	public record Failure(String orderNo, String code, String message) {
	}

	public record BulkStatusResult(OrderStatus status, int requested, List<String> succeeded, List<Failure> failed) {
	}

	private final OrderService orderService;

	public BulkOrderStatusService(OrderService orderService) {
		this.orderService = orderService;
	}

	public BulkStatusResult change(AuthMember admin, BulkStatusRequest req) {
		if (req.status() == null || !ALLOWED.contains(req.status())) {
			throw ApiException.validation("일괄 변경은 배송 준비 · 배송 중 · 배송 완료만 할 수 있습니다.", "status", "PREPARING, SHIPPING, DELIVERED");
		}
		Set<String> orderNos = new LinkedHashSet<>();
		if (req.orderNos() != null) {
			req.orderNos().stream().filter(s -> s != null && !s.isBlank()).map(String::trim).forEach(orderNos::add);
		}
		if (orderNos.isEmpty() || orderNos.size() > MAX_ORDERS) {
			throw ApiException.validation("주문을 1~" + MAX_ORDERS + "건 선택해 주세요.", "orderNos", "1~" + MAX_ORDERS + "건");
		}
		List<String> ok = new ArrayList<>();
		List<Failure> failed = new ArrayList<>();
		for (String orderNo : orderNos) {
			try {
				orderService.adminChangeStatus(admin, orderNo, req.status());
				ok.add(orderNo);
			} catch (ApiException e) {
				failed.add(new Failure(orderNo, e.getCode(), e.getMessage()));
			}
		}
		return new BulkStatusResult(req.status(), orderNos.size(), ok, failed);
	}
}
