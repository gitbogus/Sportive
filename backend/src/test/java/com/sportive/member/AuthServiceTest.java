package com.sportive.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sportive.common.ApiException;
import com.sportive.coupon.CouponService;
import com.sportive.point.PointService;
import com.sportive.security.JwtProvider;
import com.sportive.security.RefreshTokenService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 로그인 규칙 (MEM-003: 5회 연속 실패 시 10분 잠금) — 저장소 · 암호화는 Mockito 로 대체 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	MemberRepository memberRepository;
	@Mock
	PasswordEncoder passwordEncoder;
	@Mock
	CouponService couponService;
	@Mock
	PointService pointService;
	@Mock
	RefreshTokenService refreshTokenService;

	private AuthService authService;
	private Member member;

	@BeforeEach
	void setUp() {
		JwtProvider jwt = new JwtProvider("unit-test-secret-key-0123456789-abcdef", 30, Clock.systemUTC());
		authService = new AuthService(memberRepository, passwordEncoder, jwt, couponService, pointService, refreshTokenService);
		member = new Member("user1", "hash", "테스트", "u@test", "010-1234-5678", Member.Role.USER);
		member.setId(1L);
		when(memberRepository.findByLoginId("user1")).thenReturn(Optional.of(member));
	}

	private static String code(Throwable e) {
		return ((ApiException) e).getCode();
	}

	@Test
	@DisplayName("성공하면 Access 토큰 + Refresh 토큰을 발급하고 실패 횟수를 초기화")
	void success() {
		member.setFailCount(3);
		when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
		when(refreshTokenService.issue(1L)).thenReturn("refresh-raw");
		AuthService.Session s = authService.login("user1", "pw");
		assertThat(s.body().accessToken()).isNotBlank();
		assertThat(s.body().expiresIn()).isEqualTo(1800);
		assertThat(s.refreshToken()).isEqualTo("refresh-raw");
		assertThat(member.getFailCount()).isZero();
	}

	@Test
	@DisplayName("4번째 실패까지는 횟수만 늘고, 5번째 실패에서 10분 잠금")
	void lockOnFifthFailure() {
		when(passwordEncoder.matches("bad", "hash")).thenReturn(false);
		for (int i = 1; i <= 4; i++) {
			assertThatThrownBy(() -> authService.login("user1", "bad")).satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_CREDENTIALS"));
			assertThat(member.getFailCount()).isEqualTo(i);
			assertThat(member.getLockedUntil()).isNull();
		}
		Instant before = Instant.now();
		assertThatThrownBy(() -> authService.login("user1", "bad")).satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_CREDENTIALS"));
		assertThat(member.getLockedUntil()).isBetween(before.plusSeconds(599), before.plusSeconds(601));
		assertThat(member.getFailCount()).isZero();
	}

	@Test
	@DisplayName("잠금 중에는 비밀번호가 맞아도 LOGIN_LOCKED (비밀번호 확인도 하지 않음)")
	void locked() {
		member.setLockedUntil(Instant.now().plusSeconds(60));
		assertThatThrownBy(() -> authService.login("user1", "pw")).satisfies(e -> assertThat(code(e)).isEqualTo("LOGIN_LOCKED"));
		verify(passwordEncoder, never()).matches("pw", "hash");
		verify(refreshTokenService, never()).issue(anyLong());
	}

	@Test
	@DisplayName("정지 회원은 비밀번호가 맞으면 MEMBER_SUSPENDED")
	void suspended() {
		member.setStatus(Member.Status.SUSPENDED);
		when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
		assertThatThrownBy(() -> authService.login("user1", "pw")).satisfies(e -> assertThat(code(e)).isEqualTo("MEMBER_SUSPENDED"));
	}

	@Test
	@DisplayName("탈퇴 회원은 없는 아이디와 같은 메시지 (아이디 존재 여부를 드러내지 않음)")
	void withdrawn() {
		member.setStatus(Member.Status.WITHDRAWN);
		assertThatThrownBy(() -> authService.login("user1", "pw")).satisfies(e -> assertThat(code(e)).isEqualTo("INVALID_CREDENTIALS"));
	}
}
