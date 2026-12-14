package com.sportive.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sportive.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Access 토큰 (BR-026: 30분) 발급 · 검증 */
class JwtProviderTest {

	private static final String SECRET = "unit-test-secret-key-0123456789-abcdef";
	private final MutableClock clock = new MutableClock();
	private JwtProvider jwt;

	@BeforeEach
	void setUp() {
		clock.set(Instant.parse("2026-12-14T00:00:00Z"));
		jwt = new JwtProvider(SECRET, 30, clock);
	}

	@Test
	void roundTrip() {
		JwtProvider.Verification v = jwt.verify(jwt.issue(42L));
		assertThat(v.valid()).isTrue();
		assertThat(v.memberId()).isEqualTo(42L);
		assertThat(jwt.ttlSeconds()).isEqualTo(1800);
	}

	@Test
	@DisplayName("29분 59초까지 유효, 30분이 되면 만료 (서명은 맞으므로 expired=true → 클라이언트가 갱신)")
	void expiryBoundary() {
		String token = jwt.issue(1L);
		clock.advance(Duration.ofSeconds(1799));
		assertThat(jwt.verify(token).valid()).isTrue();
		clock.advance(Duration.ofSeconds(1));
		JwtProvider.Verification v = jwt.verify(token);
		assertThat(v.valid()).isFalse();
		assertThat(v.expired()).isTrue();
		assertThat(v.memberId()).isEqualTo(1L);
	}

	@Test
	@DisplayName("다른 키로 서명한 토큰은 무효 (만료 표시도 하지 않음)")
	void otherSecret() {
		String forged = new JwtProvider("another-secret-key-0123456789-abcdefgh", 30, clock).issue(1L);
		JwtProvider.Verification v = jwt.verify(forged);
		assertThat(v.valid()).isFalse();
		assertThat(v.expired()).isFalse();
	}

	@Test
	@DisplayName("내용(sub)을 바꾸면 서명이 맞지 않아 무효")
	void tamperedPayload() {
		String[] parts = jwt.issue(1L).split("\\.");
		String other = jwt.issue(2L).split("\\.")[1];
		assertThat(jwt.verify(parts[0] + "." + other + "." + parts[2]).valid()).isFalse();
	}

	@Test
	void garbage() {
		assertThat(jwt.verify("not-a-token").valid()).isFalse();
		assertThat(jwt.verify("a.b.c").valid()).isFalse();
		assertThat(jwt.verify("").valid()).isFalse();
	}

	@Test
	@DisplayName("비밀키가 32바이트보다 짧으면 시작하지 않는다")
	void shortSecret() {
		assertThatThrownBy(() -> new JwtProvider("short", 30, clock)).isInstanceOf(IllegalStateException.class);
	}
}
