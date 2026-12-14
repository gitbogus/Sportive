package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.common.ApiException;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderDtos.PaymentDto;
import com.sportive.order.PaymentService;
import com.sportive.security.AuthMember;
import com.sportive.support.IntegrationTestSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** TST-003 동시성: 스레드 풀로 같은 순간에 결제 요청을 보낸다 */
class PaymentConcurrencyIT extends IntegrationTestSupport {

	@Autowired
	PaymentService paymentService;

	/** 모든 작업을 동시에 시작시키고 결과(성공한 결제 또는 오류 코드)를 모은다 */
	private static List<Object> runTogether(List<Callable<PaymentDto>> tasks) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<Object>> futures = new ArrayList<>();
			for (Callable<PaymentDto> task : tasks) {
				futures.add(pool.submit(() -> {
					start.await();
					try {
						return task.call();
					} catch (ApiException e) {
						return e.getCode();
					}
				}));
			}
			start.countDown();
			List<Object> results = new ArrayList<>();
			for (Future<Object> f : futures) {
				results.add(f.get(60, TimeUnit.SECONDS));
			}
			return results;
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	@DisplayName("IT-001 (TC-115): 재고 1개 옵션에 10명이 동시에 결제 → 성공 1, 재고 부족 9, 재고 0, 초과 판매 없음")
	void lastItem() throws Exception {
		long optionId = data.option(30_000, 1);
		List<Callable<PaymentDto>> tasks = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			AuthMember m = data.member();
			OrderDto order = data.order(m, optionId);
			String key = "it-stock-" + order.orderNo();
			tasks.add(() -> paymentService.pay(m, order.orderNo(), "1111", key));
		}
		List<Object> results = runTogether(tasks);

		assertThat(results).filteredOn(PaymentDto.class::isInstance).hasSize(1);
		assertThat(results).filteredOn("OUT_OF_STOCK"::equals).hasSize(9);
		assertThat(data.stock(optionId)).isZero();
		assertThat(data.count("SELECT count(*) FROM inventory_history WHERE option_id = :o AND type = 'ORDER'", Map.of("o", optionId)))
				.isEqualTo(1);
	}

	@Test
	@DisplayName("IT-002 (BR-018): 같은 쿠폰을 적용한 주문 2개를 동시에 결제 → 하나만 성공, 쿠폰은 한 번만 사용")
	void sameCoupon() throws Exception {
		long optionId = data.option(60_000, 10);
		AuthMember m = data.member();
		long memberCouponId = data.coupon(m, 5_000);
		OrderDto a = data.order(m, optionId, 1, memberCouponId);
		OrderDto b = data.order(m, optionId, 1, memberCouponId);
		List<Object> results = runTogether(List.of(
				() -> paymentService.pay(m, a.orderNo(), "1111", "it-coupon-a-" + a.orderNo()),
				() -> paymentService.pay(m, b.orderNo(), "1111", "it-coupon-b-" + b.orderNo())));

		assertThat(results).filteredOn(PaymentDto.class::isInstance).hasSize(1);
		assertThat(results).filteredOn("COUPON_UNAVAILABLE"::equals).hasSize(1);
		assertThat(data.count("SELECT count(*) FROM member_coupon WHERE member_coupon_id = :id AND status = 'USED'", Map.of("id", memberCouponId)))
				.isEqualTo(1);
		assertThat(data.stock(optionId)).isEqualTo(9);
	}

	@Test
	@DisplayName("IT-003 (PAY-006): 같은 멱등성 키로 5번 동시에 결제 → 결제는 1건, 모두 같은 결과")
	void sameIdempotencyKey() throws Exception {
		long optionId = data.option(20_000, 10);
		AuthMember m = data.member();
		OrderDto order = data.order(m, optionId, 2, null);
		String key = "it-idem-" + order.orderNo();
		List<Callable<PaymentDto>> tasks = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			tasks.add(() -> paymentService.pay(m, order.orderNo(), "1111", key));
		}
		List<Object> results = runTogether(tasks);

		assertThat(results).allSatisfy(r -> assertThat(r).isInstanceOf(PaymentDto.class));
		assertThat(results).extracting(r -> ((PaymentDto) r).paymentId()).containsOnly(((PaymentDto) results.get(0)).paymentId());
		assertThat(data.count("SELECT count(*) FROM payment WHERE idempotency_key = :k", Map.of("k", key))).isEqualTo(1);
		assertThat(data.stock(optionId)).isEqualTo(8);
		assertThat(data.status(order.orderNo())).isEqualTo("PAID");
	}
}
