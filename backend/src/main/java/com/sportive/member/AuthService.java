package com.sportive.member;

import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.member.MemberDtos.LoginResponse;
import com.sportive.member.MemberDtos.MemberDto;
import com.sportive.member.MemberDtos.SignupRequest;
import com.sportive.security.JwtProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;
	private final com.sportive.coupon.CouponService couponService;
	private final com.sportive.point.PointService pointService;
	private final com.sportive.security.RefreshTokenService refreshTokenService;

	/** 로그인 · 갱신 결과: 응답 본문과 쿠키로 보낼 Refresh 토큰 원문 */
	public record Session(LoginResponse body, String refreshToken) {
	}

	public AuthService(MemberRepository memberRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider,
			com.sportive.coupon.CouponService couponService, com.sportive.point.PointService pointService,
			com.sportive.security.RefreshTokenService refreshTokenService) {
		this.refreshTokenService = refreshTokenService;
		this.couponService = couponService;
		this.pointService = pointService;
		this.memberRepository = memberRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtProvider = jwtProvider;
	}

	/**
	 * MEM-003: 5회 연속 실패 시 10분 잠금. 아이디 존재 여부가 드러나지 않도록 같은 메시지를 쓴다.
	 * 실패 횟수는 예외를 던져도 저장해야 하므로 ApiException 에서는 롤백하지 않는다.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public Session login(String loginId, String password) {
		ApiException invalid = new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "아이디 또는 비밀번호가 올바르지 않습니다.");
		if (loginId == null || password == null) {
			throw invalid;
		}
		Member m = memberRepository.findByLoginId(loginId.trim())
				.filter(x -> x.getStatus() != Member.Status.WITHDRAWN)
				.orElseThrow(() -> invalid);
		Instant now = Instant.now();
		if (m.getLockedUntil() != null && m.getLockedUntil().isAfter(now)) {
			throw new ApiException(HttpStatus.LOCKED, "LOGIN_LOCKED", "로그인 실패가 5회 누적되어 10분간 로그인할 수 없습니다.");
		}
		if (!passwordEncoder.matches(password, m.getPasswordHash())) {
			m.setFailCount(m.getFailCount() + 1);
			if (m.getFailCount() >= Rules.LOGIN_MAX_FAILURES) {
				m.setLockedUntil(now.plus(Duration.ofMinutes(Rules.LOGIN_LOCK_MINUTES)));
				m.setFailCount(0);
			}
			throw invalid;
		}
		if (m.getStatus() == Member.Status.SUSPENDED) {
			throw new ApiException(HttpStatus.FORBIDDEN, "MEMBER_SUSPENDED", "이용이 정지된 계정입니다. 고객센터로 문의해 주세요.");
		}
		m.setFailCount(0);
		m.setLockedUntil(null);
		return session(m, refreshTokenService.issue(m.getId()));
	}

	/** MEM-011: Refresh 토큰으로 Access 토큰 재발급 (Refresh 도 회전) */
	@Transactional(noRollbackFor = ApiException.class)
	public Session refresh(String refreshToken) {
		var rotation = refreshTokenService.rotate(refreshToken);
		Member m = memberRepository.findById(rotation.memberId()).orElseThrow();
		return session(m, rotation.refreshToken());
	}

	private Session session(Member m, String refreshToken) {
		return new Session(new LoginResponse(jwtProvider.issue(m.getId()), jwtProvider.ttlSeconds(), MemberDto.from(m)), refreshToken);
	}

	@Transactional(readOnly = true)
	public boolean isLoginIdAvailable(String loginId) {
		return loginId != null && !memberRepository.existsByLoginId(loginId.trim());
	}

	@Transactional
	public MemberDto signup(SignupRequest req) {
		Rules.errors()
				.check("loginId", Rules.loginId(req.loginId()))
				.check("password", Rules.password(req.password()))
				.check("name", Rules.name(req.name()))
				.check("email", Rules.email(req.email()))
				.check("phone", Rules.phone(req.phone()))
				.throwIfAny();
		if (memberRepository.existsByLoginId(req.loginId())) {
			throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_LOGIN_ID", "이미 사용 중인 아이디입니다.",
					List.of(new ApiException.FieldError("loginId", "이미 사용 중인 아이디입니다.")));
		}
		String email = req.email().trim().toLowerCase();
		if (memberRepository.existsByEmail(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "이미 가입된 이메일입니다.",
					List.of(new ApiException.FieldError("email", "이미 가입된 이메일입니다.")));
		}
		Member m = memberRepository.save(new Member(req.loginId(), passwordEncoder.encode(req.password()), req.name().trim(), email, req.phone(),
				Member.Role.USER));
		couponService.issueSignupCoupons(m); // CPN-004 가입 축하 쿠폰
		pointService.earnForSignup(m.getId(), m.getLoginId()); // PNT-003 가입 적립
		return MemberDto.from(m);
	}
}
