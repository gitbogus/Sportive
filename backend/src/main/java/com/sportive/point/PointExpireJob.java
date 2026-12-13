package com.sportive.point;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * PNT-008: 매일 00:10(서울) 유효기간이 지난 적립금을 소멸 처리한다.
 * 잔액 조회 · 사용 때도 그 회원 것을 먼저 소멸시키므로, 이 배치는 접속하지 않는 회원의 원장 정리용이다.
 * sportive.jobs.enabled=false 면 등록하지 않는다 (자동화 테스트 환경에서 데이터가 저절로 바뀌지 않게).
 */
@Component
@ConditionalOnProperty(name = "sportive.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class PointExpireJob {

	private static final Logger log = LoggerFactory.getLogger(PointExpireJob.class);

	private final PointService pointService;

	public PointExpireJob(PointService pointService) {
		this.pointService = pointService;
	}

	@Scheduled(cron = "0 10 0 * * *", zone = "Asia/Seoul")
	public void run() {
		int members = pointService.expireAll(Instant.now());
		if (members > 0) {
			log.info("적립금 소멸 처리: 회원 {}명", members);
		}
	}
}
