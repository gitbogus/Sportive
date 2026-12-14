package com.sportive.member;

import com.sportive.member.MemberDtos.AddressDto;
import com.sportive.member.MemberDtos.AvailabilityResponse;
import com.sportive.member.MemberDtos.LoginRequest;
import com.sportive.member.MemberDtos.LoginResponse;
import com.sportive.member.MemberDtos.MemberDto;
import com.sportive.member.MemberDtos.PasswordRequest;
import com.sportive.member.MemberDtos.SignupRequest;
import com.sportive.member.MemberDtos.UpdateMeRequest;
import com.sportive.security.AuthMember;
import com.sportive.security.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MemberController {

	private final AuthService authService;
	private final MemberService memberService;
	private final RefreshTokenService refreshTokenService;

	/** Refresh 토큰 쿠키: JS 에서 읽을 수 없고(HttpOnly) 인증 API 경로로만 전송된다 */
	static final String REFRESH_COOKIE = "sportive_rt";
	static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

	public MemberController(AuthService authService, MemberService memberService, RefreshTokenService refreshTokenService) {
		this.authService = authService;
		this.memberService = memberService;
		this.refreshTokenService = refreshTokenService;
	}

	private ResponseCookie refreshCookie(HttpServletRequest req, String value, java.time.Duration maxAge) {
		// HTTPS 로 들어온 요청(프록시 뒤 포함)이면 Secure
		boolean secure = req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
		return ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(secure).sameSite("Lax").path(REFRESH_COOKIE_PATH)
				.maxAge(maxAge).build();
	}

	private LoginResponse withCookie(HttpServletRequest req, HttpServletResponse res, AuthService.Session s) {
		res.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(req, s.refreshToken(), refreshTokenService.ttl()).toString());
		return s.body();
	}

	private void clearCookie(HttpServletRequest req, HttpServletResponse res) {
		res.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(req, "", java.time.Duration.ZERO).toString());
	}

	@PostMapping("/auth/login")
	public LoginResponse login(@RequestBody LoginRequest req, HttpServletRequest http, HttpServletResponse res) {
		return withCookie(http, res, authService.login(req.loginId(), req.password()));
	}

	/** MEM-011: 쿠키의 Refresh 토큰으로 Access 토큰 재발급. 실패하면 쿠키를 지우고 401 REFRESH_TOKEN_INVALID */
	@PostMapping("/auth/refresh")
	public LoginResponse refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken, HttpServletRequest http,
			HttpServletResponse res) {
		try {
			return withCookie(http, res, authService.refresh(refreshToken));
		} catch (com.sportive.common.ApiException e) {
			clearCookie(http, res);
			throw e;
		}
	}

	/** MEM-004: 이 기기 로그아웃 — Refresh 토큰 폐기 + 쿠키 삭제 (Access 토큰은 클라이언트가 지운다) */
	@PostMapping("/auth/logout")
	public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken, HttpServletRequest http,
			HttpServletResponse res) {
		refreshTokenService.revokeFamily(refreshToken);
		clearCookie(http, res);
		return ResponseEntity.noContent().build();
	}

	/** MEM-004: 모든 기기에서 로그아웃 */
	@PostMapping("/auth/logout-all")
	public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AuthMember me, HttpServletRequest http, HttpServletResponse res) {
		refreshTokenService.revokeAll(me.memberId());
		clearCookie(http, res);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/auth/check-id")
	public AvailabilityResponse checkId(@RequestParam String loginId) {
		return new AvailabilityResponse(authService.isLoginIdAvailable(loginId));
	}

	@PostMapping("/auth/signup")
	public ResponseEntity<MemberDto> signup(@RequestBody SignupRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(req));
	}

	@GetMapping("/members/me")
	public MemberDto me(@AuthenticationPrincipal AuthMember me) {
		return memberService.me(me.memberId());
	}

	@PatchMapping("/members/me")
	public MemberDto update(@AuthenticationPrincipal AuthMember me, @RequestBody UpdateMeRequest req) {
		return memberService.update(me.memberId(), req);
	}

	@GetMapping("/members/me/address")
	public AddressDto address(@AuthenticationPrincipal AuthMember me) {
		return memberService.address(me.memberId());
	}

	@PatchMapping("/members/me/password")
	public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthMember me, @RequestBody PasswordRequest req) {
		memberService.changePassword(me.memberId(), req.current(), req.next());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/members/me")
	public ResponseEntity<Void> withdraw(@AuthenticationPrincipal AuthMember me) {
		memberService.withdraw(me.memberId());
		return ResponseEntity.noContent().build();
	}
}
