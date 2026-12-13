package com.sportive.seed;

import com.sportive.member.MemberRepository;
import com.sportive.point.PointService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 샘플 적립금 (적립금 원장이 비어 있을 때만). 이미 데이터가 있는 DB 에도 적립금만 채운다.
 * - user1: 10,000원, user2: 3,000원 (관리자 지급, 사유 "샘플 적립금")
 */
@Component
@Order(3)
public class PointSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(PointSeeder.class);

	private final boolean enabled;
	private final TransactionTemplate tx;
	private final JdbcTemplate jdbc;
	private final MemberRepository memberRepository;
	private final PointService pointService;

	public PointSeeder(@Value("${sportive.seed.enabled}") boolean enabled, PlatformTransactionManager txManager, JdbcTemplate jdbc,
			MemberRepository memberRepository, PointService pointService) {
		this.enabled = enabled;
		this.tx = new TransactionTemplate(txManager);
		this.jdbc = jdbc;
		this.memberRepository = memberRepository;
		this.pointService = pointService;
	}

	@Override
	public void run(ApplicationArguments args) {
		Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT 1 FROM point_history LIMIT 1) t", Integer.class);
		if (!enabled || rows == null || rows > 0) {
			return;
		}
		tx.executeWithoutResult(s -> {
			memberRepository.findByLoginId("user1").ifPresent(m -> pointService.adminAdjust("SYSTEM", m.getId(), 10_000, "샘플 적립금"));
			memberRepository.findByLoginId("user2").ifPresent(m -> pointService.adminAdjust("SYSTEM", m.getId(), 3_000, "샘플 적립금"));
		});
		log.info("샘플 적립금 지급 완료");
	}
}
