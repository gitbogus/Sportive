package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.support.IntegrationTestSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.TestPropertySource;

/** BR-027: 배치를 켜면(운영 기본값) 정해진 시각으로 등록된다 — cron 식 오류는 서버 시작 때만 드러나므로 여기서 확인 */
@TestPropertySource(properties = "sportive.jobs.enabled=true")
class ScheduledJobsIT extends IntegrationTestSupport {

	@Autowired
	List<ScheduledTaskHolder> holders;

	@Test
	@DisplayName("미결제 취소 5분마다, 자동 구매 확정 03:00, 토큰 정리 03:30, 적립금 소멸 00:10 (서울)")
	void registered() {
		List<String> crons = holders.stream().flatMap(h -> h.getScheduledTasks().stream()).map(t -> t.getTask())
				.filter(CronTask.class::isInstance).map(t -> ((CronTask) t).getExpression()).toList();
		assertThat(crons).contains("0 */5 * * * *", "0 0 3 * * *", "0 30 3 * * *", "0 10 0 * * *");
	}
}
