package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sportive.claim.ClaimDtos.Action;
import com.sportive.claim.ClaimDtos.ClaimDto;
import com.sportive.claim.ClaimDtos.ClaimRequest;
import com.sportive.claim.ClaimDtos.ClaimView;
import com.sportive.claim.ClaimDtos.ExchangeItemRequest;
import com.sportive.claim.ClaimDtos.ProcessRequest;
import com.sportive.claim.ClaimDtos.Reason;
import com.sportive.claim.ClaimDtos.Status;
import com.sportive.claim.ClaimDtos.Type;
import com.sportive.claim.ClaimService;
import com.sportive.common.ApiException;
import com.sportive.order.OrderAutoService;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderStatus;
import com.sportive.order.PaymentService;
import com.sportive.security.AuthMember;
import com.sportive.support.IntegrationTestSupport;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CLM-001 ~ CLM-004 교환 · 반품 (BR-030): 상태 전이, 금액 · 재고 복구, 자동 확정과의 관계 */
class ClaimIT extends IntegrationTestSupport {

	@Autowired
	ClaimService claimService;

	@Autowired
	PaymentService paymentService;

	@Autowired
	OrderAutoService orderAutoService;

	Instant now;
	AuthMember admin;

	@BeforeEach
	void setUp() {
		now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		clock.set(now);
		admin = data.admin();
	}

	/** 결제 후 deliveredAgo 전에 배송 완료된 주문 */
	private OrderDto delivered(AuthMember m, long optionId, int qty, Duration deliveredAgo) {
		OrderDto o = data.order(m, optionId, qty, null);
		paymentService.pay(m, o.orderNo(), "1111", "it-claim-" + o.orderNo());
		data.delivered(o.orderNo(), now.minus(deliveredAgo));
		return o;
	}

	private static ClaimRequest ret(Reason reason) {
		return new ClaimRequest(Type.RETURN, reason, "사이즈가 맞지 않아요", null);
	}

	private ClaimDto process(ClaimDto c, Action action) {
		return claimService.process(admin, c.claimId(), new ProcessRequest(action, action == Action.REJECT ? "사용 흔적이 있습니다" : null));
	}

	private String code(Runnable r) {
		try {
			r.run();
		} catch (ApiException e) {
			return e.getCode();
		}
		return "OK";
	}

	@Test
	@DisplayName("반품: 신청 → 승인 → 회수 완료 = REFUNDED, 재고 복구, 환불액 = 결제액 − 반품 배송비 3,000원, 알림 · 작업 로그")
	void returnFlow() {
		long optionId = data.option(30_000, 10);
		AuthMember m = data.member();
		OrderDto o = delivered(m, optionId, 2, Duration.ofDays(2));
		assertThat(data.stock(optionId)).isEqualTo(8);

		ClaimDto c = claimService.request(m, o.orderNo(), ret(Reason.CHANGE_OF_MIND));
		assertThat(c.status()).isEqualTo(Status.REQUESTED);
		assertThat(c.returnFee()).isEqualTo(3_000);
		assertThat(c.orderStatus()).isEqualTo(OrderStatus.CLAIM_REQUESTED);

		// 신청 중에는 7일이 지나도 자동 구매 확정되지 않는다
		clock.advance(Duration.ofDays(10));
		orderAutoService.confirmDelivered();
		assertThat(data.status(o.orderNo())).isEqualTo("CLAIM_REQUESTED");

		assertThat(process(c, Action.APPROVE).orderStatus()).isEqualTo(OrderStatus.RETURNING);
		ClaimDto done = process(c, Action.COMPLETE);
		assertThat(done.status()).isEqualTo(Status.COMPLETED);
		assertThat(done.orderStatus()).isEqualTo(OrderStatus.REFUNDED);
		assertThat(done.refundAmount()).isEqualTo(60_000 - 3_000);
		assertThat(data.stock(optionId)).isEqualTo(10);
		assertThat(data.count("SELECT count(*) FROM payment p JOIN orders o ON o.order_id = p.order_id WHERE o.order_no = :no AND p.status = 'CANCELLED'",
				Map.of("no", o.orderNo()))).isEqualTo(1);
		assertThat(data.count("SELECT count(*) FROM notification WHERE member_id = :m AND type = 'CLAIM'", Map.of("m", m.memberId()))).isEqualTo(2);
		assertThat(data.count("SELECT count(*) FROM admin_audit_log WHERE target_type = 'CLAIM' AND target_id = :id",
				Map.of("id", String.valueOf(c.claimId())))).isEqualTo(2);
	}

	@Test
	@DisplayName("불량 · 오배송 사유 반품은 배송비를 받지 않는다")
	void sellerFaultNoFee() {
		long optionId = data.option(20_000, 5);
		AuthMember m = data.member();
		OrderDto o = delivered(m, optionId, 1, Duration.ofDays(1));
		ClaimDto c = claimService.request(m, o.orderNo(), ret(Reason.DEFECT));
		assertThat(c.returnFee()).isZero();
		process(c, Action.APPROVE);
		assertThat(process(c, Action.COMPLETE).refundAmount()).isEqualTo(o.totalAmount());
	}

	@Test
	@DisplayName("거절되면 DELIVERED 로 돌아가고, 자동 구매 확정은 신청 기간을 뺀 남은 기간부터 센다")
	void rejectResumesRemainingPeriod() {
		long optionId = data.option(20_000, 5);
		AuthMember m = data.member();
		OrderDto o = delivered(m, optionId, 1, Duration.ofDays(3)); // 3일 지남
		ClaimDto c = claimService.request(m, o.orderNo(), ret(Reason.SIZE));

		clock.advance(Duration.ofDays(2)); // 신청 중 2일 (세지 않음)
		ClaimDto rejected = process(c, Action.REJECT);
		assertThat(rejected.status()).isEqualTo(Status.REJECTED);
		assertThat(rejected.rejectReason()).isEqualTo("사용 흔적이 있습니다");
		assertThat(rejected.orderStatus()).isEqualTo(OrderStatus.DELIVERED);

		clock.advance(Duration.ofDays(4).minusSeconds(1)); // 3일 + 3일 23시간 59분 59초
		orderAutoService.confirmDelivered();
		assertThat(data.status(o.orderNo())).isEqualTo("DELIVERED");

		clock.advance(Duration.ofSeconds(1)); // 정확히 7일
		orderAutoService.confirmDelivered();
		assertThat(data.status(o.orderNo())).isEqualTo("CONFIRMED");

		// 거절된 주문은 다시 신청할 수 없다 (주문당 1회)
		assertThat(code(() -> claimService.request(m, o.orderNo(), ret(Reason.SIZE)))).isEqualTo("CLAIM_NOT_ALLOWED");
	}

	@Test
	@DisplayName("교환: 같은 가격의 다른 옵션으로 회수 완료 → 옵션 교체 · 재고 이동 · 새 운송장 · PREPARING")
	void exchangeFlow() {
		long a = data.option(40_000, 5);
		long b = data.siblingOption(a, "270", 0, 3);
		long pricier = data.siblingOption(a, "280", 1_000, 3);
		AuthMember m = data.member();
		OrderDto o = delivered(m, a, 1, Duration.ofDays(1));
		Long itemId = o.items().get(0).orderItemId();

		ClaimView view = claimService.view(m, o.orderNo());
		assertThat(view.canRequest()).isTrue();
		assertThat(view.deadline()).isEqualTo(now.plus(Duration.ofDays(6)));
		assertThat(view.items().get(0).options()).extracting(x -> x.optionId()).containsExactly(a, b); // 가격이 다른 옵션은 제외

		// 가격이 다른 옵션으로는 교환 불가
		assertThat(code(() -> claimService.request(m, o.orderNo(),
				new ClaimRequest(Type.EXCHANGE, Reason.SIZE, "한 치수 크게", List.of(new ExchangeItemRequest(itemId, pricier))))))
				.isEqualTo("VALIDATION_ERROR");

		ClaimDto c = claimService.request(m, o.orderNo(),
				new ClaimRequest(Type.EXCHANGE, Reason.SIZE, "한 치수 크게", List.of(new ExchangeItemRequest(itemId, b))));
		assertThat(c.returnFee()).isZero();
		assertThat(c.items()).singleElement().satisfies(i -> {
			assertThat(i.oldOptionId()).isEqualTo(a);
			assertThat(i.newOptionId()).isEqualTo(b);
		});
		process(c, Action.APPROVE);
		ClaimDto done = process(c, Action.COMPLETE);

		assertThat(done.orderStatus()).isEqualTo(OrderStatus.PREPARING);
		assertThat(data.stock(a)).isEqualTo(5); // 4 + 회수 1
		assertThat(data.stock(b)).isEqualTo(2); // 3 - 발송 1
		assertThat(data.count("SELECT count(*) FROM order_item WHERE order_item_id = :i AND option_id = :b AND option_name = '블랙 / 270'",
				Map.of("i", itemId, "b", b))).isEqualTo(1);
		assertThat(data.count("SELECT count(*) FROM orders WHERE order_no = :no AND tracking_no IS NOT NULL", Map.of("no", o.orderNo())))
				.isEqualTo(1);
	}

	@Test
	@DisplayName("교환 회수 완료 시 새 옵션 재고가 없으면 409, 클레임은 승인 상태로 남는다")
	void exchangeOutOfStock() {
		long a = data.option(40_000, 5);
		long b = data.siblingOption(a, "270", 0, 1);
		AuthMember m = data.member();
		OrderDto o = delivered(m, a, 1, Duration.ofDays(1));
		ClaimDto c = claimService.request(m, o.orderNo(), new ClaimRequest(Type.EXCHANGE, Reason.SIZE, "교환",
				List.of(new ExchangeItemRequest(o.items().get(0).orderItemId(), b))));
		process(c, Action.APPROVE);
		jdbcUpdate("UPDATE product_option SET stock = 0 WHERE option_id = " + b);

		assertThat(code(() -> process(c, Action.COMPLETE))).isEqualTo("OUT_OF_STOCK");
		assertThat(data.status(o.orderNo())).isEqualTo("RETURNING");
		assertThat(data.stock(a)).isEqualTo(4);
	}

	@Test
	@DisplayName("신청 불가: 배송 완료 7일 경과 · 배송 전 · 중복 신청 → 409, 남의 주문 → 403, 잘못된 처리 순서 → 409")
	void notAllowed() {
		long optionId = data.option(20_000, 10);
		AuthMember m = data.member();

		OrderDto expired = delivered(m, optionId, 1, Duration.ofDays(7));
		assertThat(code(() -> claimService.request(m, expired.orderNo(), ret(Reason.SIZE)))).isEqualTo("CLAIM_NOT_ALLOWED");
		assertThat(claimService.view(m, expired.orderNo()).canRequest()).isFalse();

		OrderDto lastSecond = delivered(m, optionId, 1, Duration.ofDays(7).minusSeconds(1));
		assertThat(code(() -> claimService.request(m, lastSecond.orderNo(), ret(Reason.SIZE)))).isEqualTo("OK");
		assertThat(code(() -> claimService.request(m, lastSecond.orderNo(), ret(Reason.SIZE)))).isEqualTo("CLAIM_NOT_ALLOWED");

		OrderDto paidOnly = data.order(m, optionId, 1, null);
		paymentService.pay(m, paidOnly.orderNo(), "1111", "it-claim-" + paidOnly.orderNo());
		assertThat(code(() -> claimService.request(m, paidOnly.orderNo(), ret(Reason.SIZE)))).isEqualTo("CLAIM_NOT_ALLOWED");

		OrderDto other = delivered(m, optionId, 1, Duration.ofDays(1));
		assertThat(code(() -> claimService.request(data.member(), other.orderNo(), ret(Reason.SIZE)))).isEqualTo("FORBIDDEN");

		ClaimDto c = claimService.request(m, other.orderNo(), ret(Reason.SIZE));
		assertThat(code(() -> process(c, Action.COMPLETE))).isEqualTo("INVALID_CLAIM_STATUS"); // 승인 전 회수 완료 불가
		assertThat(code(() -> claimService.process(admin, c.claimId(), new ProcessRequest(Action.REJECT, " ")))).isEqualTo("VALIDATION_ERROR");
		assertThat(code(() -> claimService.process(admin, -1L, new ProcessRequest(Action.APPROVE, null)))).isEqualTo("CLAIM_NOT_FOUND");
		assertThatThrownBy(() -> claimService.request(m, other.orderNo(), new ClaimRequest(Type.RETURN, null, "", null)))
				.isInstanceOf(ApiException.class);
	}

	private void jdbcUpdate(String sql) {
		jdbc.getJdbcTemplate().update(sql);
	}

	@Autowired
	org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;
}
