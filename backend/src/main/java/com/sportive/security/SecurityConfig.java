package com.sportive.security;

import com.sportive.member.MemberRepository;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider, MemberRepository memberRepository) throws Exception {
		http.csrf(c -> c.disable())
				.httpBasic(b -> b.disable())
				.formLogin(f -> f.disable())
				.logout(l -> l.disable())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(a -> a
						.requestMatchers(HttpMethod.POST, "/auth/login", "/auth/signup", "/auth/logout", "/auth/refresh").permitAll()
						.requestMatchers(HttpMethod.GET, "/auth/check-id", "/categories", "/brands", "/products", "/products/**", "/notices")
						.permitAll()
						.requestMatchers("/error").permitAll()
						.requestMatchers("/admin/**").hasRole("ADMIN")
						.anyRequest().authenticated())
				.exceptionHandling(e -> e
						.authenticationEntryPoint((req, res, ex) -> {
							if (Boolean.TRUE.equals(req.getAttribute(JwtAuthFilter.TOKEN_EXPIRED_ATTR))) {
								writeError(res, 401, "TOKEN_EXPIRED", "로그인 시간이 만료되었습니다.");
							} else {
								writeError(res, 401, "UNAUTHORIZED", "로그인이 필요합니다.");
							}
						})
						.accessDeniedHandler((req, res, ex) -> writeError(res, 403, "FORBIDDEN", "접근 권한이 없습니다.")))
				.addFilterBefore(new JwtAuthFilter(jwtProvider, memberRepository), UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	private static void writeError(HttpServletResponse res, int status, String code, String message) throws IOException {
		res.setStatus(status);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		res.setCharacterEncoding(StandardCharsets.UTF_8.name());
		String traceId = UUID.randomUUID().toString().substring(0, 8);
		res.getWriter().write("{\"code\":\"%s\",\"message\":\"%s\",\"status\":%d,\"traceId\":\"%s\"}".formatted(code, message, status, traceId));
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** 폼 로그인을 쓰지 않으므로 기본 인메모리 사용자 생성을 막는다. */
	@Bean
	UserDetailsService userDetailsService() {
		return username -> {
			throw new UsernameNotFoundException(username);
		};
	}
}
