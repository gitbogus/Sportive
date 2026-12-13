package com.sportive.point;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

public final class PointDtos {

	private PointDtos() {
	}

	/** PNT-009: 잔액, 30일 이내 소멸 예정 금액, 사용 규칙 */
	public record PointSummary(int balance, int expiringSoon, Instant expiringSoonUntil, int minUsableBalance, int useUnit) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record PointHistoryDto(Long pointHistoryId, String type, String reason, String memo, int amount, int balanceAfter, Instant expiresAt,
			String orderNo, Instant createdAt) {
	}

	/** PNT-004: amount 양수 = 지급, 음수 = 회수 */
	public record AdminPointRequest(Integer amount, String memo) {
	}
}
