package com.sportive.order;

import com.sportive.security.RefreshTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * BR-027 정해진 시각에 도는 배치. 로직은 OrderAutoService(Clock 주입)에 있고 여기서는 부르기만 한다.
 * sportive.jobs.enabled=false 면 등록하지 않는다 (자동화 테스트 환경에서 데이터가 저절로 바뀌지 않게).
 */
@Component
@ConditionalOnProperty(name = "sportive.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class OrderAutoJobs {

	private static final Logger log = LoggerFactory.getLogger(OrderAutoJobs.class);

	private final OrderAutoService orderAutoService;
	private final RefreshTokenService refreshTokenService;

	public OrderAutoJobs(OrderAutoService orderAutoService, RefreshTokenService refreshTokenService) {
		this.orderAutoService = orderAutoService;
		this.refreshTokenService = refreshTokenService;
	}

	/** ORD-008: 5분마다 미결제 30분 경과 주문 취소 */
	@Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
	public void cancelUnpaid() {
		int n = orderAutoService.cancelUnpaid();
		if (n > 0) {
			log.info("미결제 자동 취소: {}건", n);
		}
	}

	/** ORD-007: 매일 03:00 배송 완료 7일 경과 주문 구매 확정 */
	@Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
	public void confirmDelivered() {
		int n = orderAutoService.confirmDelivered();
		if (n > 0) {
			log.info("자동 구매 확정: {}건", n);
		}
	}

	/** 매일 03:30 만료된 Refresh 토큰 정리 */
	@Scheduled(cron = "0 30 3 * * *", zone = "Asia/Seoul")
	public void purgeRefreshTokens() {
		int n = refreshTokenService.purgeExpired();
		if (n > 0) {
			log.info("만료 Refresh 토큰 정리: {}건", n);
		}
	}
}
