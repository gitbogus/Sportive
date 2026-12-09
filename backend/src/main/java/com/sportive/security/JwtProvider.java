package com.sportive.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** HS256 JWT 발급·검증. sub=회원 ID, exp=만료 시각(초). */
@Component
public class JwtProvider {

	private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
	private static final Base64.Decoder DEC = Base64.getUrlDecoder();
	private static final String HEADER = ENC.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

	private final SecretKeySpec key;
	private final long ttlSeconds;
	private final JsonMapper json = JsonMapper.builder().build();

	public JwtProvider(@Value("${sportive.jwt.secret}") String secret, @Value("${sportive.jwt.access-token-minutes}") long minutes) {
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("sportive.jwt.secret 은 32바이트 이상이어야 합니다.");
		}
		this.key = new SecretKeySpec(bytes, "HmacSHA256");
		this.ttlSeconds = minutes * 60;
	}

	public String issue(Long memberId) {
		long now = Instant.now().getEpochSecond();
		String payload = json.writeValueAsString(Map.of("sub", String.valueOf(memberId), "iat", now, "exp", now + ttlSeconds));
		String unsigned = HEADER + "." + ENC.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
		return unsigned + "." + ENC.encodeToString(sign(unsigned));
	}

	/** 서명·만료가 유효하면 회원 ID, 아니면 null */
	public Long verify(String token) {
		try {
			String[] parts = token.split("\\.");
			if (parts.length != 3 || !parts[0].equals(HEADER)) {
				return null;
			}
			byte[] expected = sign(parts[0] + "." + parts[1]);
			if (!MessageDigest.isEqual(expected, DEC.decode(parts[2]))) {
				return null;
			}
			Map<?, ?> claims = json.readValue(DEC.decode(parts[1]), Map.class);
			long exp = ((Number) claims.get("exp")).longValue();
			if (Instant.now().getEpochSecond() >= exp) {
				return null;
			}
			return Long.valueOf(String.valueOf(claims.get("sub")));
		} catch (RuntimeException e) {
			return null;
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
