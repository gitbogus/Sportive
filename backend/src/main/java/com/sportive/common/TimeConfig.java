package com.sportive.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 현재 시각은 Clock 빈으로 얻는다. 테스트에서는 고정 시계로 바꿔 시간 경계(30분 · 7일 · 토큰 만료)를 검증한다.
 */
@Configuration
public class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}
