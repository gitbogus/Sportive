package com.sportive.seed;

import com.sportive.common.Rules;
import com.sportive.coupon.Coupon;
import com.sportive.coupon.CouponRepository;
import com.sportive.coupon.MemberCoupon;
import com.sportive.coupon.MemberCouponRepository;
import com.sportive.member.MemberRepository;
import java.time.Instant;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 샘플 쿠폰 (쿠폰 테이블이 비어 있을 때만). DataSeeder 다음에 실행되어, 이미 데이터가 있는 DB 에도 쿠폰만 채운다.
 * - 가입 축하 10% (SIGNUP): 새로 가입하는 회원에게 자동 지급
 * - 5만원 이상 5,000원 (ADMIN): user1 에게 지급
 * - 코드 SPORTIVE2026 3,000원 (CODE, 1,000장)
 */
@Component
@Order(2)
public class CouponSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(CouponSeeder.class);

	private final boolean enabled;
	private final TransactionTemplate tx;
	private final CouponRepository couponRepository;
	private final MemberCouponRepository memberCouponRepository;
	private final MemberRepository memberRepository;

	public CouponSeeder(@Value("${sportive.seed.enabled}") boolean enabled, PlatformTransactionManager txManager, CouponRepository couponRepository,
			MemberCouponRepository memberCouponRepository, MemberRepository memberRepository) {
		this.enabled = enabled;
		this.tx = new TransactionTemplate(txManager);
		this.couponRepository = couponRepository;
		this.memberCouponRepository = memberCouponRepository;
		this.memberRepository = memberRepository;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!enabled || couponRepository.count() > 0) {
			return;
		}
		tx.executeWithoutResult(s -> seed());
		log.info("샘플 쿠폰 생성 완료");
	}

	private void seed() {
		LocalDate from = Rules.today().withDayOfYear(1);
		LocalDate to = from.plusYears(2).minusDays(1);
		couponRepository.save(new Coupon("가입 축하 10% 할인", null, Coupon.DiscountType.PERCENT, 10, 5_000, 30_000, from, to, 30,
				Coupon.IssueType.SIGNUP, null, "SYSTEM"));
		Coupon admin = couponRepository.save(new Coupon("5만원 이상 5,000원 할인", null, Coupon.DiscountType.FIXED, 5_000, null, 50_000, from, to,
				null, Coupon.IssueType.ADMIN, null, "SYSTEM"));
		couponRepository.save(new Coupon("SPORTIVE 2026 웰컴 3,000원", "SPORTIVE2026", Coupon.DiscountType.FIXED, 3_000, null, 30_000, from, to,
				null, Coupon.IssueType.CODE, 1_000, "SYSTEM"));
		memberRepository.findByLoginId("user1").ifPresent(m -> {
			memberCouponRepository.save(new MemberCoupon(m, admin, Instant.now()));
			admin.setIssuedCount(1);
		});
	}
}
