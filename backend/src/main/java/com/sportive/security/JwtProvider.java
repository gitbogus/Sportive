package com.sportive.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** HS256 JWT(Access 토큰) 발급·검증. sub=회원 ID, exp=만료 시각(초). 수명은 BR-026 (30분). */
@Component
public class JwtProvider {

	private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
	private static final Base64.Decoder DEC = Base64.getUrlDecoder();
	private static final String HEADER = ENC.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

	/** 검증 결과. 서명이 맞지만 만료된 토큰은 expired=true (클라이언트가 Refresh 로 갱신해야 함) */
	public record Verification(Long memberId, boolean expired) {

		static final Verification INVALID = new Verification(null, false);

		public boolean valid() {
			return memberId != null && !expired;
		}
	}

	private final SecretKeySpec key;
	private final long ttlSeconds;
	private final Clock clock;
	private final JsonMapper json = JsonMapper.builder().build();

	public JwtProvider(@Value("${sportive.jwt.secret}") String secret, @Value("${sportive.jwt.access-token-minutes}") long minutes, Clock clock) {
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("sportive.jwt.secret 은 32바이트 이상이어야 합니다.");
		}
		if (minutes <= 0) {
			throw new IllegalStateException("sportive.jwt.access-token-minutes 는 1 이상이어야 합니다.");
		}
		this.key = new SecretKeySpec(bytes, "HmacSHA256");
		this.ttlSeconds = minutes * 60;
		this.clock = clock;
	}

	public long ttlSeconds() {
		return ttlSeconds;
	}

	public String issue(Long memberId) {
		long now = clock.instant().getEpochSecond();
		String payload = json.writeValueAsString(Map.of("sub", String.valueOf(memberId), "iat", now, "exp", now + ttlSeconds));
		String unsigned = HEADER + "." + ENC.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
		return unsigned + "." + ENC.encodeToString(sign(unsigned));
	}

	/** 서명·형식이 틀리면 INVALID, 서명은 맞고 만료됐으면 expired=true */
	public Verification verify(String token) {
		try {
			String[] parts = token.split("\\.");
			if (parts.length != 3 || !parts[0].equals(HEADER)) {
				return Verification.INVALID;
			}
			byte[] expected = sign(parts[0] + "." + parts[1]);
			if (!MessageDigest.isEqual(expected, DEC.decode(parts[2]))) {
				return Verification.INVALID;
			}
			Map<?, ?> claims = json.readValue(DEC.decode(parts[1]), Map.class);
			long exp = ((Number) claims.get("exp")).longValue();
			Long memberId = Long.valueOf(String.valueOf(claims.get("sub")));
			return new Verification(memberId, clock.instant().getEpochSecond() >= exp);
		} catch (RuntimeException e) {
			return Verification.INVALID;
		}
	}

	private byte[] sign(String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(key);
			return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}
}
