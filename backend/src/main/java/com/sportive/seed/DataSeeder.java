package com.sportive.seed;

import com.sportive.board.Inquiry;
import com.sportive.board.InquiryRepository;
import com.sportive.board.Notice;
import com.sportive.board.NoticeRepository;
import com.sportive.member.Member;
import com.sportive.member.MemberAddress;
import com.sportive.member.MemberAddressRepository;
import com.sportive.member.MemberRepository;
import com.sportive.order.Order;
import com.sportive.order.OrderItem;
import com.sportive.order.OrderRepository;
import com.sportive.order.OrderStatus;
import com.sportive.order.Payment;
import com.sportive.order.PaymentRepository;
import com.sportive.product.Category;
import com.sportive.product.CategoryRepository;
import com.sportive.product.Product;
import com.sportive.product.ProductOption;
import com.sportive.product.ProductRepository;
import com.sportive.review.Review;
import com.sportive.review.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 빈 DB에 테스트 데이터를 넣는다 (기획서 4-5). 회원이 한 명이라도 있으면 아무것도 하지 않는다.
 * 고정 시드 난수를 써서 매번 같은 상품·주문이 만들어진다. 모든 브랜드·상품은 가상 데이터다.
 * 시드 계정은 모두 같은 테스트 비밀번호(sportive.seed.test-password)를 쓴다.
 */
@Component
@org.springframework.core.annotation.Order(1)
public class DataSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
	private static final Duration DAY = Duration.ofDays(1);

	private final boolean enabled;
	private final String testPassword;
	private final TransactionTemplate tx;
	private final PasswordEncoder passwordEncoder;
	private final EntityManager em;
	private final MemberRepository memberRepository;
	private final MemberAddressRepository addressRepository;
	private final CategoryRepository categoryRepository;
	private final ProductRepository productRepository;
	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final ReviewRepository reviewRepository;
	private final NoticeRepository noticeRepository;
	private final InquiryRepository inquiryRepository;

	public DataSeeder(@Value("${sportive.seed.enabled}") boolean enabled, @Value("${sportive.seed.test-password}") String testPassword,
			PlatformTransactionManager txManager, PasswordEncoder passwordEncoder, EntityManager em, MemberRepository memberRepository,
			MemberAddressRepository addressRepository, CategoryRepository categoryRepository, ProductRepository productRepository,
			OrderRepository orderRepository, PaymentRepository paymentRepository, ReviewRepository reviewRepository,
			NoticeRepository noticeRepository, InquiryRepository inquiryRepository) {
		this.enabled = enabled;
		this.testPassword = testPassword;
		this.tx = new TransactionTemplate(txManager);
		this.passwordEncoder = passwordEncoder;
		this.em = em;
		this.memberRepository = memberRepository;
		this.addressRepository = addressRepository;
		this.categoryRepository = categoryRepository;
		this.productRepository = productRepository;
		this.orderRepository = orderRepository;
		this.paymentRepository = paymentRepository;
		this.reviewRepository = reviewRepository;
		this.noticeRepository = noticeRepository;
		this.inquiryRepository = inquiryRepository;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!enabled || memberRepository.count() > 0) {
			return;
		}
		long started = System.currentTimeMillis();
		tx.executeWithoutResult(s -> seed());
		log.info("시드 데이터 생성 완료 ({} ms)", System.currentTimeMillis() - started);
	}

	/** mulberry32 — 프론트 목업과 같은 난수열 */
	static final class Rnd {
		private int s;

		Rnd(int seed) {
			this.s = seed;
		}

		double next() {
			s += 0x6d2b79f5;
			int t = (s ^ (s >>> 15)) * (s | 1);
			t ^= t + (t ^ (t >>> 7)) * (t | 61);
			return Integer.toUnsignedLong(t ^ (t >>> 14)) / 4294967296.0;
		}

		int below(int n) {
			return (int) Math.floor(next() * n);
		}

		<T> T pick(List<T> list) {
			return list.get(below(list.size()));
		}
	}

	// ───────────────────────── 상품 ─────────────────────────

	private record Spec(int min, int max, List<String> sizes) {
	}

	private static final List<String> BRANDS = List.of("SPORTIVE", "AEROFIT", "STRIDEX", "VOLTA", "PEAKLINE", "KINETIQ");
	private static final List<String> SHOE = List.of("240", "250", "260", "270", "280", "290");
	private static final List<String> WEAR = List.of("S", "M", "L", "XL");
	private static final List<String> COLORS = List.of("블랙", "화이트", "라임", "네이비", "그레이");
	private static final List<String> PREFIX = List.of("스위프트", "템포", "플렉스", "에어로", "스톰", "베이퍼", "하이퍼", "클래식", "레이서", "피닉스", "노바", "볼트");
	private static final List<String> SUFFIX = List.of("", "", " 2", " 프로", " 라이트", " EVO", " 엘리트");
	private static final Map<String, Spec> SPEC = Map.ofEntries(
			Map.entry("러닝화", new Spec(69_000, 199_000, SHOE)),
			Map.entry("농구화", new Spec(99_000, 219_000, SHOE)),
			Map.entry("축구화", new Spec(59_000, 189_000, SHOE)),
			Map.entry("트레이닝화", new Spec(59_000, 139_000, SHOE)),
			Map.entry("상의", new Spec(29_000, 89_000, WEAR)),
			Map.entry("하의", new Spec(35_000, 99_000, WEAR)),
			Map.entry("세트", new Spec(89_000, 169_000, WEAR)),
			Map.entry("바람막이", new Spec(69_000, 159_000, WEAR)),
			Map.entry("볼캡", new Spec(25_000, 45_000, List.of("FREE"))),
			Map.entry("러닝캡", new Spec(29_000, 49_000, List.of("FREE"))),
			Map.entry("버킷햇", new Spec(29_000, 55_000, List.of("FREE"))),
			Map.entry("축구공", new Spec(19_000, 89_000, List.of("4호", "5호"))),
			Map.entry("보호대", new Spec(15_000, 39_000, List.of("S", "M", "L"))),
			Map.entry("축구 양말", new Spec(9_000, 19_000, List.of("FREE"))),
			Map.entry("농구공", new Spec(25_000, 99_000, List.of("6호", "7호"))),
			Map.entry("스포츠 가방", new Spec(39_000, 129_000, List.of("FREE"))),
			Map.entry("물병", new Spec(9_000, 29_000, List.of("500ml", "750ml"))),
			Map.entry("장갑", new Spec(15_000, 45_000, List.of("S", "M", "L"))));

	private List<Product> seedProducts(Instant now) {
		Rnd rnd = new Rnd(20261209);
		List<Category> subs = categoryRepository.findAllByOrderByDepthAscSortOrderAsc().stream().filter(c -> c.getDepth() == 2)
				.sorted((a, b) -> Long.compare(a.getId(), b.getId())).toList();
		List<Product> products = new ArrayList<>();
		for (int i = 1; i <= 240; i++) {
			Category sub = subs.get((i - 1) % subs.size());
			Spec spec = SPEC.get(sub.getName());
			String brand = rnd.pick(BRANDS);
			int price = (int) Math.round((spec.min() + rnd.next() * (spec.max() - spec.min())) / 1000) * 1000;
			int startIdx = (int) Math.floor(rnd.next() * Math.max(1, spec.sizes().size() - 2));
			List<String> sizes = spec.sizes().subList(startIdx, Math.min(spec.sizes().size(), startIdx + Math.min(3, spec.sizes().size())));
			String c1 = rnd.pick(COLORS);
			List<String> colors = rnd.next() < 0.5 ? List.of(c1) : List.of(c1, rnd.pick(COLORS.stream().filter(c -> !c.equals(c1)).toList()));
			boolean allSoldOut = i % 37 == 0;

			String name = null;
			List<int[]> stocks = new ArrayList<>();
			List<String[]> optionKeys = new ArrayList<>();
			for (String color : colors) {
				for (String size : sizes) {
					if (optionKeys.size() >= 6) {
						break;
					}
					double r = rnd.next();
					int stock = allSoldOut ? 0 : r < 0.06 ? 0 : r < 0.14 ? 1 + rnd.below(9) : 10 + rnd.below(140);
					optionKeys.add(new String[] { size, color });
					stocks.add(new int[] { stock });
				}
			}
			name = rnd.pick(PREFIX) + " " + sub.getName() + rnd.pick(SUFFIX);
			Product.Status status = i % 13 == 0 ? Product.Status.STOPPED : Product.Status.ON_SALE;
			int salesCount = (int) Math.floor(Math.pow(rnd.next(), 3) * 5000);
			rnd.next(); // 목업의 평균 평점 자리 (난수열 유지용)
			rnd.next(); // 목업의 리뷰 수 자리
			Instant createdAt = now.minus(DAY.multipliedBy(rnd.below(365))).minusMillis((long) Math.floor(rnd.next() * DAY.toMillis()));
			String description = brand + "의 " + name + "은(는) 일상 훈련부터 경기까지 함께하도록 설계된 " + sub.getName() + "입니다. "
					+ "가볍고 통기성이 뛰어난 소재로 오래 사용해도 편안하며, 내구성을 높인 마감으로 거친 환경에서도 형태를 유지합니다.\n\n"
					+ "· 소재: 폴리에스터 / 합성 소재 (가상 상품)\n· 원산지: 테스트 데이터\n· 세탁: 찬물 단독 손세탁 권장";
			String code = "SPT-%03d-%05d".formatted(sub.getId(), i);
			Product p = new Product(code, name, brand, price, sub.getId(), status, description);
			p.setSalesCount(salesCount);
			p.setCreatedAt(createdAt);
			for (int k = 0; k < optionKeys.size(); k++) {
				p.addOption(optionKeys.get(k)[0], optionKeys.get(k)[1], stocks.get(k)[0]);
			}
			products.add(p);
		}
		return productRepository.saveAll(products);
	}

	// ───────────────────────── 전체 시드 ─────────────────────────

	private static final List<String> REVIEW_TEXT = List.of(
			"쿠셔닝이 좋아서 장거리 러닝에도 발이 편해요. 사이즈는 정사이즈로 맞습니다.",
			"디자인이 깔끔하고 마감이 좋아요. 배송도 빨랐습니다.",
			"가볍고 통기성이 좋아서 운동할 때 만족스럽게 쓰고 있어요.",
			"색감이 사진과 거의 같아요. 재구매 의사 있습니다.",
			"생각보다 조금 작게 나온 것 같아요. 반 치수 크게 추천합니다.",
			"가격 대비 품질이 괜찮습니다. 데일리로 쓰기 좋아요.",
			"친구 선물로 샀는데 반응이 좋았어요!",
			"무난하게 잘 쓰고 있습니다. 내구성은 조금 더 써 봐야 알 것 같아요.");

	private void seed() {
		Instant now = Instant.now();
		Rnd rnd = new Rnd(77);
		String hash = passwordEncoder.encode(testPassword);

		// 회원
		List<Member> members = new ArrayList<>();
		members.add(member("admin", hash, "관리자", "admin@sportive.test", "010-0000-0001", Member.Role.ADMIN, now.minus(DAY.multipliedBy(400))));
		members.add(member("user1", hash, "김스포", "user1@sportive.test", "010-1234-0001", Member.Role.USER, now.minus(DAY.multipliedBy(200))));
		members.add(member("user2", hash, "이러너", "user2@sportive.test", "010-1234-0002", Member.Role.USER, now.minus(DAY.multipliedBy(120))));
		Member suspended = member("user3", hash, "박슈터", "user3@sportive.test", "010-1234-0003", Member.Role.USER, now.minus(DAY.multipliedBy(90)));
		suspended.setStatus(Member.Status.SUSPENDED);
		members.add(suspended);
		List<String> last = List.of("김", "이", "박", "최", "정", "강", "조", "윤", "장", "임");
		List<String> first = List.of("민준", "서연", "도윤", "하은", "지호", "수아", "예준", "지민", "현우", "유나");
		for (int i = 5; i <= 60; i++) {
			Instant created = now.minus(DAY.multipliedBy(rnd.below(300))).minus(i > 56 ? Duration.ZERO : DAY);
			String phone = "010-%04d-%s".formatted(2000 + i, String.valueOf(1000 + i * 7).substring(String.valueOf(1000 + i * 7).length() - 4));
			members.add(member("member%03d".formatted(i), hash, last.get(i % 10) + first.get((i * 3) % 10), "member" + i + "@sportive.test", phone,
					Member.Role.USER, created));
		}
		// 오늘 가입 회원 몇 명
		members.subList(members.size() - 3, members.size()).forEach(m -> m.setCreatedAt(now.minus(Duration.ofHours(rnd.below(5)))));
		memberRepository.saveAll(members);
		Map<String, Member> byLogin = new HashMap<>();
		members.forEach(m -> byLogin.put(m.getLoginId(), m));

		MemberAddress addr = new MemberAddress(byLogin.get("user1").getId(), MemberAddress.DEFAULT_ALIAS, true);
		addr.setRecipient("김스포");
		addr.setPhone("010-1234-0001");
		addr.setZipcode("06236");
		addr.setAddress1("서울특별시 강남구 테헤란로 123");
		addr.setAddress2("스포티브빌딩 5층");
		addressRepository.save(addr);
		MemberAddress office = new MemberAddress(byLogin.get("user1").getId(), "회사", false);
		office.setRecipient("김스포");
		office.setPhone("010-1234-0001");
		office.setZipcode("04524");
		office.setAddress1("서울특별시 중구 세종대로 110");
		office.setAddress2("12층");
		addressRepository.save(office);

		List<Product> products = seedProducts(now);

		// 공지사항
		String[][] notices = {
				{ "SPORTIVE는 테스트용 가상 쇼핑몰입니다", "이 사이트는 웹 개발 및 자동화 테스트 실습을 위한 가상 쇼핑몰입니다. 실제 결제·배송은 이루어지지 않으며, 모든 상품과 브랜드는 가상 데이터입니다.", "true" },
				{ "가상 결제 테스트 카드 안내", "결제 화면에서 다음 4자리 번호를 사용하세요.\n1111: 결제 성공\n2222: 결제 실패(CARD_DECLINED)\n3333: 5초 지연 후 성공\n그 외: INVALID_CARD 오류", "true" },
				{ "배송비 정책 안내", "주문 금액 50,000원 이상 무료배송, 미만은 배송비 3,000원이 부과됩니다.", "false" },
				{ "주문 취소 가능 시점 안내", "결제 완료·배송 준비 상태에서만 취소할 수 있습니다. 배송 중 이후에는 취소가 불가합니다(교환·반품 미지원).", "false" },
				{ "12월 정기 점검 안내 (가상)", "서비스 안정화를 위한 정기 점검이 예정되어 있습니다. (테스트용 공지)", "false" } };
		for (int i = 0; i < notices.length; i++) {
			noticeRepository.save(new Notice(notices[i][0], notices[i][1], Boolean.parseBoolean(notices[i][2]), now.minus(DAY.multipliedBy(20 - i * 3L))));
		}

		// 주문 — 최근 30일 분산 (대시보드·매출 화면용)
		List<Product> onSale = products.stream()
				.filter(p -> p.getStatus() == Product.Status.ON_SALE && p.getOptions().stream().anyMatch(o -> o.getStock() > 0)).toList();
		List<Order> orders = new ArrayList<>();
		for (int d = 30; d >= 0; d--) {
			int perDay = 4 + rnd.below(8) + (d % 7 < 2 ? 4 : 0);
			for (int k = 0; k < perDay; k++) {
				Instant t = now.minus(DAY.multipliedBy(d)).minusMillis((long) Math.floor(rnd.next() * (d == 0 ? 6 : 20) * 3_600_000));
				double r = rnd.next();
				OrderStatus status;
				if (r < 0.04) status = OrderStatus.PAYMENT_FAILED;
				else if (r < 0.07) status = OrderStatus.REFUNDED;
				else if (r < 0.09) status = OrderStatus.CANCELLED;
				else if (d > 10) status = r < 0.6 ? OrderStatus.CONFIRMED : OrderStatus.DELIVERED;
				else if (d > 4) status = r < 0.5 ? OrderStatus.DELIVERED : OrderStatus.SHIPPING;
				else if (d > 1) status = r < 0.5 ? OrderStatus.SHIPPING : OrderStatus.PREPARING;
				else status = r < 0.6 ? OrderStatus.PAID : OrderStatus.PREPARING;
				Member buyer = byLogin.get("member%03d".formatted(5 + rnd.below(56)));
				orders.add(makeOrder(rnd, onSale, buyer, t, status, now));
			}
		}
		// user1 의 주문 (마이페이지 확인용)
		Member user1 = byLogin.get("user1");
		orders.add(makeOrder(rnd, onSale, user1, now.minus(DAY.multipliedBy(25)), OrderStatus.CONFIRMED, now));
		orders.add(makeOrder(rnd, onSale, user1, now.minus(DAY.multipliedBy(9)), OrderStatus.DELIVERED, now));
		orders.add(makeOrder(rnd, onSale, user1, now.minus(DAY.multipliedBy(3)), OrderStatus.SHIPPING, now));
		orders.add(makeOrder(rnd, onSale, user1, now.minus(DAY), OrderStatus.PAID, now));
		em.flush();

		// 리뷰 — 구매 확정된 주문 상품에만 (user1 의 확정 주문은 리뷰 작성 테스트용으로 비워 둔다)
		Rnd reviewRnd = new Rnd(4242);
		for (Order o : orders) {
			if (o.getStatus() != OrderStatus.CONFIRMED || o.getMember() == user1) {
				continue;
			}
			Instant confirmedAt = o.getHistory().get(o.getHistory().size() - 1).getChangedAt();
			for (OrderItem it : o.getItems()) {
				if (reviewRnd.next() < 0.6) {
					int rating = (int) Math.max(1, Math.min(5, Math.round(4.2 + (reviewRnd.next() - 0.5) * 2.6)));
					Instant at = min(confirmedAt.plus(Duration.ofHours(1 + reviewRnd.below(48))), now);
					reviewRepository.save(new Review(it.getProductId(), it.getId(), o.getMember(), rating, reviewRnd.pick(REVIEW_TEXT), at));
				}
			}
		}

		// 문의
		Object[][] inquiries = {
				{ "user1", Inquiry.Type.DELIVERY, "배송은 언제 시작되나요?", "결제 완료 후 배송 준비까지 보통 얼마나 걸리는지 궁금합니다.", "영업일 기준 1~2일 내에 배송 준비가 시작됩니다. (가상 답변)" },
				{ "user1", Inquiry.Type.PRODUCT, "러닝화 사이즈 문의", "평소 260을 신는데 정사이즈로 주문하면 될까요?", null },
				{ "member007", Inquiry.Type.ORDER, "주문 취소 문의", "배송 준비 상태에서도 취소가 가능한가요?", null },
				{ "member012", Inquiry.Type.ETC, "회원 정보 변경", "연락처를 변경하고 싶습니다. 어디에서 바꿀 수 있나요?", null } };
		for (int i = 0; i < inquiries.length; i++) {
			Object[] q = inquiries[i];
			Instant at = now.minus(DAY.multipliedBy(8 - i));
			Inquiry inquiry = new Inquiry(byLogin.get((String) q[0]), (Inquiry.Type) q[1], (String) q[2], (String) q[3], null, at);
			if (q[4] != null) {
				inquiry.answer((String) q[4], at.plus(Duration.ofHours(1)));
			}
			inquiryRepository.save(inquiry);
		}
		log.info("시드: 회원 {}명, 상품 {}개, 주문 {}건", members.size(), products.size(), orders.size());
	}

	private static Member member(String loginId, String hash, String name, String email, String phone, Member.Role role, Instant createdAt) {
		Member m = new Member(loginId, hash, name, email, phone, role);
		m.setCreatedAt(createdAt);
		m.setUpdatedAt(createdAt);
		return m;
	}

	private static Instant min(Instant a, Instant b) {
		return a.isBefore(b) ? a : b;
	}

	/** 시드 주문을 만들 때 상태까지의 정상 경로 */
	private static List<OrderStatus> statusPath(OrderStatus status) {
		List<OrderStatus> main = List.of(OrderStatus.ORDERED, OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPING,
				OrderStatus.DELIVERED, OrderStatus.CONFIRMED);
		return switch (status) {
			case PAYMENT_FAILED -> List.of(OrderStatus.ORDERED, OrderStatus.PAYMENT_FAILED);
			case CANCELLED -> List.of(OrderStatus.ORDERED, OrderStatus.CANCELLED);
			case REFUNDED -> List.of(OrderStatus.ORDERED, OrderStatus.PAID, OrderStatus.REFUNDED);
			default -> main.subList(0, main.indexOf(status) + 1);
		};
	}

	private Order makeOrder(Rnd rnd, List<Product> onSale, Member m, Instant orderedAt, OrderStatus status, Instant now) {
		Order order = new Order(orderRepository.nextId(), m, m.getName(), m.getPhone(), "(06236) 서울특별시 강남구 테헤란로 123", false, orderedAt);
		int lines = 1 + rnd.below(3);
		List<Long> used = new ArrayList<>();
		for (int k = 0; k < lines; k++) {
			Product p = onSale.get((int) Math.floor(Math.pow(rnd.next(), 2) * onSale.size()));
			ProductOption o = p.getOptions().get(rnd.below(p.getOptions().size()));
			if (used.contains(o.getId())) {
				continue;
			}
			used.add(o.getId());
			int qty = 1 + rnd.below(2);
			order.addItem(new OrderItem(p.getId(), o.getId(), p.getName(), o.displayName(), p.getPrice(), qty));
		}
		order.calculateAmounts();

		List<OrderStatus> path = statusPath(status);
		for (int idx = 1; idx < path.size(); idx++) {
			OrderStatus to = path.get(idx);
			String by = to == OrderStatus.PAID || to == OrderStatus.PAYMENT_FAILED ? "SYSTEM" : to == OrderStatus.CONFIRMED ? m.getLoginId() : "admin";
			Instant at = min(orderedAt.plus(idx < 2 ? Duration.ofMinutes(idx) : DAY.multipliedBy(idx - 1)).plusSeconds(idx), now);
			order.changeStatus(to, by, at);
		}
		if (path.contains(OrderStatus.PREPARING)) {
			order.setTrackingNo(Order.trackingNoOf(order.getId()));
		}
		em.persist(order);

		if (path.contains(OrderStatus.PAID) || status == OrderStatus.PAYMENT_FAILED) {
			boolean failed = status == OrderStatus.PAYMENT_FAILED;
			Payment.Status ps = failed ? Payment.Status.FAILED : status == OrderStatus.REFUNDED ? Payment.Status.CANCELLED : Payment.Status.SUCCESS;
			paymentRepository.save(new Payment(order, "seed-" + order.getId(), failed ? "2222" : "1111", ps, failed ? "CARD_DECLINED" : null,
					orderedAt.plus(Duration.ofMinutes(1))));
		}
		if (path.contains(OrderStatus.PAID) && status != OrderStatus.REFUNDED) {
			Map<Long, Product> byId = new HashMap<>();
			onSale.forEach(p -> byId.put(p.getId(), p));
			order.getItems().forEach(it -> {
				Product p = byId.get(it.getProductId());
				p.setSalesCount(p.getSalesCount() + it.getQuantity());
			});
		}
		return order;
	}
}
