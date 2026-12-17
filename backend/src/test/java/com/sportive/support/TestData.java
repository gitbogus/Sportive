package com.sportive.support;

import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import com.sportive.order.OrderDtos.CreateOrderRequest;
import com.sportive.order.OrderDtos.LineRequest;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.order.OrderService;
import com.sportive.security.AuthMember;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 통합 테스트용 데이터 만들기 · 조회 (테스트마다 고유한 아이디 · 상품 코드) */
@Component
public class TestData {

	public static final String PASSWORD = "Test1234!";
	private static final AtomicInteger SEQ = new AtomicInteger();

	private final NamedParameterJdbcTemplate jdbc;
	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final OrderService orderService;

	public TestData(NamedParameterJdbcTemplate jdbc, MemberRepository memberRepository, PasswordEncoder passwordEncoder, OrderService orderService) {
		this.jdbc = jdbc;
		this.memberRepository = memberRepository;
		this.passwordEncoder = passwordEncoder;
		this.orderService = orderService;
	}

	private static String unique(String prefix) {
		return prefix + System.nanoTime() % 1_000_000 + SEQ.incrementAndGet();
	}

	public AuthMember member() {
		String loginId = unique("it");
		Member m = memberRepository.save(new Member(loginId, passwordEncoder.encode(PASSWORD), "테스트", loginId + "@it.test", "010-1234-5678", Member.Role.USER));
		return new AuthMember(m.getId(), m.getLoginId(), m.getRole());
	}

	public AuthMember admin() {
		String loginId = unique("ad");
		Member m = memberRepository.save(new Member(loginId, passwordEncoder.encode(PASSWORD), "관리자", loginId + "@it.test", "010-1234-5678", Member.Role.ADMIN));
		return new AuthMember(m.getId(), m.getLoginId(), m.getRole());
	}

	/** 같은 상품에 옵션을 하나 더 만든다 (교환 테스트). extraPrice 가 0 이 아니면 가격이 다른 옵션 */
	public long siblingOption(long optionId, String size, int extraPrice, int stock) {
		return jdbc.queryForObject("""
				INSERT INTO product_option (product_id, size, color, extra_price, stock)
				SELECT product_id, :size, '블랙', :extra, :stock FROM product_option WHERE option_id = :o RETURNING option_id
				""", new MapSqlParameterSource("o", optionId).addValue("size", size).addValue("extra", extraPrice).addValue("stock", stock), Long.class);
	}

	/** 판매 중 상품 1개 + 옵션 1개(재고 stock), 옵션 ID 반환 */
	public long option(int price, int stock) {
		Long categoryId = jdbc.queryForObject("SELECT min(category_id) FROM category WHERE depth = 2", Map.of(), Long.class);
		Long productId = jdbc.queryForObject("""
				INSERT INTO product (product_code, name, brand, price, category_id) VALUES (:code, '통합 테스트 상품', 'IT', :price, :cat)
				RETURNING product_id
				""", new MapSqlParameterSource("code", unique("IT-")).addValue("price", price).addValue("cat", categoryId), Long.class);
		return jdbc.queryForObject("""
				INSERT INTO product_option (product_id, size, color, stock) VALUES (:p, '260', '블랙', :stock) RETURNING option_id
				""", new MapSqlParameterSource("p", productId).addValue("stock", stock), Long.class);
	}

	/** 정액 할인 쿠폰을 회원에게 지급, 회원 쿠폰 ID 반환 */
	public long coupon(AuthMember member, int discount) {
		Long couponId = jdbc.queryForObject("""
				INSERT INTO coupon (name, discount_type, discount_value, valid_from, valid_to, issue_type, created_by)
				VALUES ('통합 테스트 쿠폰', 'FIXED', :d, now() - interval '1 day', now() + interval '30 day', 'ADMIN', 'it')
				RETURNING coupon_id
				""", Map.of("d", discount), Long.class);
		return jdbc.queryForObject("""
				INSERT INTO member_coupon (member_id, coupon_id, expires_at) VALUES (:m, :c, now() + interval '30 day') RETURNING member_coupon_id
				""", Map.of("m", member.memberId(), "c", couponId), Long.class);
	}

	public OrderDto order(AuthMember member, long optionId, int quantity, Long memberCouponId) {
		return orderService.create(member.memberId(), new CreateOrderRequest(List.of(new LineRequest(optionId, quantity)), false, "김테스트",
				"010-2345-6789", "06236", "서울특별시 강남구 테헤란로 123", "5층", memberCouponId, null));
	}

	public OrderDto order(AuthMember member, long optionId) {
		return order(member, optionId, 1, null);
	}

	public int stock(long optionId) {
		return jdbc.queryForObject("SELECT stock FROM product_option WHERE option_id = :id", Map.of("id", optionId), Integer.class);
	}

	public String status(String orderNo) {
		return jdbc.queryForObject("SELECT status FROM orders WHERE order_no = :no", Map.of("no", orderNo), String.class);
	}

	public int count(String sql, Map<String, ?> params) {
		return jdbc.queryForObject(sql, params, Integer.class);
	}

	/** 주문 접수 시각을 바꾼다 (미결제 자동 취소 경계 테스트) */
	public void orderedAt(String orderNo, Instant at) {
		jdbc.update("UPDATE orders SET ordered_at = :at WHERE order_no = :no", Map.of("at", Timestamp.from(at), "no", orderNo));
	}

	/** 결제 · 배송을 건너뛰고 배송 완료 상태로 만든다 (자동 구매 확정 테스트) */
	public void delivered(String orderNo, Instant deliveredAt) {
		jdbc.update("UPDATE orders SET status = 'DELIVERED' WHERE order_no = :no", Map.of("no", orderNo));
		jdbc.update("""
				INSERT INTO order_status_history (order_id, from_status, to_status, changed_by, changed_at)
				SELECT order_id, 'SHIPPING', 'DELIVERED', 'admin', :at FROM orders WHERE order_no = :no
				""", Map.of("at", Timestamp.from(deliveredAt), "no", orderNo));
	}

	public void memberStatus(long memberId, String status) {
		jdbc.update("UPDATE member SET status = :s WHERE member_id = :m", Map.of("s", status, "m", memberId));
	}

	public NamedParameterJdbcTemplate jdbc() {
		return jdbc;
	}
}
