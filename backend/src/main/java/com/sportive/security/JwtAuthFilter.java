package com.sportive.security;

import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authorization: Bearer 토큰을 검증하고, 회원이 ACTIVE 일 때만 인증한다.
 * (정지·탈퇴된 회원의 기존 토큰은 즉시 무효)
 * 서명은 맞는데 만료된 토큰이면 요청 속성에 표시해 두고, 인증이 필요한 요청이면 401 TOKEN_EXPIRED 로 응답한다 (MEM-011).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

	public static final String TOKEN_EXPIRED_ATTR = "sportive.tokenExpired";

	private final JwtProvider jwtProvider;
	private final MemberRepository memberRepository;

	public JwtAuthFilter(JwtProvider jwtProvider, MemberRepository memberRepository) {
		this.jwtProvider = jwtProvider;
		this.memberRepository = memberRepository;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader("Authorization");
		if (header != null && header.startsWith("Bearer ")) {
			JwtProvider.Verification v = jwtProvider.verify(header.substring(7).trim());
			if (v.expired()) {
				request.setAttribute(TOKEN_EXPIRED_ATTR, Boolean.TRUE);
			} else if (v.valid()) {
				memberRepository.findById(v.memberId()).filter(m -> m.getStatus() == Member.Status.ACTIVE).ifPresent(m -> {
					AuthMember principal = new AuthMember(m.getId(), m.getLoginId(), m.getRole());
					var auth = new UsernamePasswordAuthenticationToken(principal, null,
							List.of(new SimpleGrantedAuthority("ROLE_" + m.getRole().name())));
					SecurityContextHolder.getContext().setAuthentication(auth);
				});
			}
		}
		chain.doFilter(request, response);
	}
}
