package com.sportive.security;

import com.sportive.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh 토큰 (MEM-011 · BR-026).
 * - 원문(무작위 32바이트)은 HttpOnly 쿠키로만 내려보내고, DB 에는 SHA-256 해시만 둔다.
 * - 회전: 갱신할 때마다 같은 계열(family)로 새 토큰을 발급하고 이전 토큰은 사용 처리한다.
 * - 재사용 탐지: 이미 쓰였거나 폐기된 토큰이 다시 오면 탈취로 보고 그 회원의 토큰을 모두 폐기한다.
 * - 회원이 ACTIVE 가 아니면(정지·탈퇴) 갱신하지 않고 토큰을 모두 폐기한다.
 */
@Service
@Transactional
public class RefreshTokenService {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();

	/** 갱신 결과: 회원 ID 와 새 Refresh 토큰 원문 */
	public record Rotation(Long memberId, String refreshToken) {
	}

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;
	private final Duration ttl;

	public RefreshTokenService(NamedParameterJdbcTemplate jdbc, Clock clock, @Value("${sportive.jwt.refresh-token-days:14}") long days) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.ttl = Duration.ofDays(days);
	}

	public Duration ttl() {
		return ttl;
	}

	/** 로그인: 새 계열로 발급 */
	public String issue(Long memberId) {
		return insert(memberId, UUID.randomUUID(), clock.instant());
	}

	/** 갱신: 유효하면 회전, 아니면 401 REFRESH_TOKEN_INVALID */
	@Transactional(noRollbackFor = ApiException.class)
	public Rotation rotate(String raw) {
		if (raw == null || raw.isBlank() || raw.length() > 100) {
			throw invalid();
		}
		Instant now = clock.instant();
		List<Map<String, Object>> rows = jdbc.queryForList("""
				SELECT t.token_id, t.member_id, t.family_id, t.expires_at, t.used_at, t.revoked_at, m.status
				FROM refresh_token t JOIN member m ON m.member_id = t.member_id
				WHERE t.token_hash = :h
				FOR UPDATE OF t
				""", Map.of("h", hash(raw)));
		if (rows.isEmpty()) {
			throw invalid();
		}
		Map<String, Object> t = rows.get(0);
		Long memberId = ((Number) t.get("member_id")).longValue();
		if (t.get("used_at") != null || t.get("revoked_at") != null) {
			revokeAll(memberId); // 재사용 탐지 → 이 회원의 모든 기기 로그아웃 (커밋되도록 noRollbackFor)
			throw invalid();
		}
		if (!"ACTIVE".equals(t.get("status"))) {
			revokeAll(memberId);
			throw invalid();
		}
		if (!((Timestamp) t.get("expires_at")).toInstant().isAfter(now)) {
			throw invalid();
		}
		jdbc.update("UPDATE refresh_token SET used_at = :now WHERE token_id = :id",
				new MapSqlParameterSource("now", Timestamp.from(now)).addValue("id", t.get("token_id")));
		return new Rotation(memberId, insert(memberId, (UUID) t.get("family_id"), now));
	}

	/** 로그아웃: 이 기기(같은 계열)의 토큰만 폐기. 모르는 토큰이면 아무것도 하지 않는다 */
	public void revokeFamily(String raw) {
		if (raw == null || raw.isBlank() || raw.length() > 100) {
			return;
		}
		jdbc.update("""
				UPDATE refresh_token SET revoked_at = :now
				WHERE revoked_at IS NULL AND family_id = (SELECT family_id FROM refresh_token WHERE token_hash = :h)
				""", new MapSqlParameterSource("now", Timestamp.from(clock.instant())).addValue("h", hash(raw)));
	}

	/** 모든 기기에서 로그아웃 · 비밀번호 변경 · 정지 · 탈퇴 · 재사용 탐지 */
	public int revokeAll(Long memberId) {
		return jdbc.update("UPDATE refresh_token SET revoked_at = :now WHERE member_id = :m AND revoked_at IS NULL",
				new MapSqlParameterSource("now", Timestamp.from(clock.instant())).addValue("m", memberId));
	}

	/** 만료된 지 하루 넘은 토큰 정리 (배치) */
	public int purgeExpired() {
		return jdbc.update("DELETE FROM refresh_token WHERE expires_at < :cutoff",
				Map.of("cutoff", Timestamp.from(clock.instant().minus(Duration.ofDays(1)))));
	}

	private String insert(Long memberId, UUID familyId, Instant now) {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String raw = ENC.encodeToString(bytes);
		jdbc.update("""
				INSERT INTO refresh_token (member_id, token_hash, family_id, expires_at, created_at)
				VALUES (:m, :h, :f, :exp, :now)
				""", new MapSqlParameterSource("m", memberId).addValue("h", hash(raw)).addValue("f", familyId)
				.addValue("exp", Timestamp.from(now.plus(ttl))).addValue("now", Timestamp.from(now)));
		return raw;
	}

	static String hash(String raw) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static ApiException invalid() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "로그인이 만료되었습니다. 다시 로그인해 주세요.");
	}
}
