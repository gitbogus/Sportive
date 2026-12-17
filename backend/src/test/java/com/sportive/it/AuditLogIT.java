package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sportive.admin.AdminService;
import com.sportive.admin.BulkOrderStatusService;
import com.sportive.admin.BulkOrderStatusService.BulkStatusRequest;
import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.AuditLogDto;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.common.ApiException;
import com.sportive.coupon.Coupon;
import com.sportive.coupon.CouponDtos.CouponDto;
import com.sportive.coupon.CouponDtos.CreateCouponRequest;
import com.sportive.coupon.CouponDtos.IssueRequest;
import com.sportive.coupon.CouponDtos.UpdateCouponRequest;
import com.sportive.coupon.CouponService;
import com.sportive.member.Member;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderService;
import com.sportive.order.OrderStatus;
import com.sportive.order.PaymentService;
import com.sportive.point.PointService;
import com.sportive.product.Product;
import com.sportive.security.AuthMember;
import com.sportive.support.IntegrationTestSupport;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** ADM-009 · ADM-010 작업 로그 (BR-032): 대상 작업마다 기록, 실패하면 기록 없음, 수정 · 삭제 불가 */
class AuditLogIT extends IntegrationTestSupport {

	@Autowired
	AdminService adminService;

	@Autowired
	OrderService orderService;

	@Autowired
	BulkOrderStatusService bulkService;

	@Autowired
	CouponService couponService;

	@Autowired
	PointService pointService;

	@Autowired
	PaymentService paymentService;

	@Autowired
	AuditLogService auditLogService;

	@Autowired
	NamedParameterJdbcTemplate jdbc;

	private List<AuditLogDto> logsOf(AuthMember admin) {
		return auditLogService.list(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), admin.loginId(), null, null, 0, 100).content();
	}

	private Long productOf(long optionId) {
		return jdbc.queryForObject("SELECT product_id FROM product_option WHERE option_id = :o", Map.of("o", optionId), Long.class);
	}

	@Test
	@DisplayName("상품 · 재고 · 주문 상태 · 회원 상태 · 쿠폰 · 적립금 변경마다 작업자 · 대상 · 변경 전후 값이 남는다")
	void recordsEveryTarget() {
		AuthMember admin = data.admin();
		AuthMember m = data.member();
		long optionId = data.option(10_000, 5);
		OrderDto o = data.order(m, optionId);
		paymentService.pay(m, o.orderNo(), "1111", "it-audit-" + o.orderNo());

		adminService.setProductStatus(admin, productOf(optionId), Product.Status.STOPPED);
		adminService.adjustStock(admin, optionId, 20, "입고");
		orderService.adminChangeStatus(admin, o.orderNo(), OrderStatus.PREPARING);
		adminService.setMemberStatus(admin, m.memberId(), Member.Status.SUSPENDED);
		CouponDto coupon = couponService.create(admin, new CreateCouponRequest("작업 로그 쿠폰", null, Coupon.DiscountType.FIXED, 1_000, null, 10_000,
				LocalDate.now(), LocalDate.now().plusDays(10), null, Coupon.IssueType.ADMIN, null));
		couponService.update(admin, coupon.couponId(), new UpdateCouponRequest(null, Coupon.Status.STOPPED));
		couponService.update(admin, coupon.couponId(), new UpdateCouponRequest(null, Coupon.Status.ACTIVE));
		couponService.issue(admin, coupon.couponId(), new IssueRequest(List.of(data.member().memberId()), null));
		pointService.adminAdjust(admin, data.member().memberId(), 5_000, "이벤트 지급");

		List<AuditLogDto> logs = logsOf(admin);
		assertThat(logs).extracting(AuditLogDto::action).containsExactlyInAnyOrder("PRODUCT_STATUS", "STOCK_ADJUST", "ORDER_STATUS",
				"MEMBER_STATUS", "COUPON_CREATE", "COUPON_UPDATE", "COUPON_UPDATE", "COUPON_ISSUE", "POINT_GRANT");
		assertThat(logs).allSatisfy(l -> {
			assertThat(l.adminId()).isEqualTo(admin.memberId());
			assertThat(l.adminLoginId()).isEqualTo(admin.loginId());
		});
		AuditLogDto stock = logs.stream().filter(l -> l.action().equals("STOCK_ADJUST")).findFirst().orElseThrow();
		assertThat(stock.targetType()).isEqualTo(TargetType.STOCK);
		assertThat(stock.targetId()).isEqualTo(String.valueOf(optionId));
		assertThat(stock.before().get("stock").asInt()).isEqualTo(4);
		assertThat(stock.after().get("stock").asInt()).isEqualTo(20);
		AuditLogDto order = logs.stream().filter(l -> l.action().equals("ORDER_STATUS")).findFirst().orElseThrow();
		assertThat(order.targetId()).isEqualTo(o.orderNo());
		assertThat(order.before().get("status").asString()).isEqualTo("PAID");
		assertThat(order.after().get("status").asString()).isEqualTo("PREPARING");

		// 대상 유형 · 대상 ID 필터
		assertThat(auditLogService.list(null, null, admin.loginId(), TargetType.COUPON, String.valueOf(coupon.couponId()), 0, 100).content())
				.hasSize(4);
	}

	@Test
	@DisplayName("실패한 작업 · 바뀐 것이 없는 작업은 기록하지 않고, 일괄 변경은 성공한 주문만 기록한다")
	void noLogOnFailure() {
		AuthMember admin = data.admin();
		AuthMember m = data.member();
		long optionId = data.option(10_000, 5);
		OrderDto paid = data.order(m, optionId);
		paymentService.pay(m, paid.orderNo(), "1111", "it-audit-" + paid.orderNo());
		OrderDto unpaid = data.order(m, optionId);

		assertThatThrownBy(() -> adminService.adjustStock(admin, -1L, 10, "없는 옵션")).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> orderService.adminChangeStatus(admin, unpaid.orderNo(), OrderStatus.SHIPPING)).isInstanceOf(ApiException.class);
		adminService.setMemberStatus(admin, m.memberId(), Member.Status.ACTIVE); // 이미 ACTIVE
		assertThat(logsOf(admin)).isEmpty();

		var result = bulkService.change(admin, new BulkStatusRequest(List.of(paid.orderNo(), unpaid.orderNo()), OrderStatus.PREPARING));
		assertThat(result.succeeded()).containsExactly(paid.orderNo());
		assertThat(logsOf(admin)).extracting(AuditLogDto::targetId).containsExactly(paid.orderNo());
	}

	@Test
	@DisplayName("작업 로그는 수정 · 삭제할 수 없다 (DB 트리거)")
	void immutable() {
		AuthMember admin = data.admin();
		adminService.adjustStock(admin, data.option(10_000, 1), 2, "입고");
		Long logId = logsOf(admin).get(0).logId();

		assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET summary = '변조' WHERE log_id = :id", Map.of("id", logId)))
				.isInstanceOf(DataAccessException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM admin_audit_log WHERE log_id = :id", Map.of("id", logId)))
				.isInstanceOf(DataAccessException.class);
		assertThat(logsOf(admin)).hasSize(1);
	}
}
