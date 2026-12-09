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
import org.springframework.http.HttpStatus;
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

	public MemberController(AuthService authService, MemberService memberService) {
		this.authService = authService;
		this.memberService = memberService;
	}

	@PostMapping("/auth/login")
	public LoginResponse login(@RequestBody LoginRequest req) {
		return authService.login(req.loginId(), req.password());
	}

	/** 토큰은 무상태(JWT)라 클라이언트가 지우면 된다. 감사 로그 등을 위해 엔드포인트만 둔다. */
	@PostMapping("/auth/logout")
	public ResponseEntity<Void> logout() {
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
