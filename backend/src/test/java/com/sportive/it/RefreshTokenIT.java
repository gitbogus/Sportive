package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.security.AuthMember;
import com.sportive.support.IntegrationTestSupport;
import com.sportive.support.TestData;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** MEM-011 · BR-026: 실제 HTTP 로 로그인 → 쿠키 → 갱신(회전) → 재사용 탐지 · 만료 · 로그아웃 */
class RefreshTokenIT extends IntegrationTestSupport {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private final HttpClient http = HttpClient.newHttpClient();

	@Value("${local.server.port}")
	int port;

	private AuthMember member;

	@BeforeEach
	void setUp() {
		member = data.member();
	}

	private record Res(int status, JsonNode body, Optional<String> setCookie) {
		String code() {
			return body.path("code").asString();
		}

		/** Set-Cookie 의 sportive_rt 값 (삭제 쿠키면 빈 문자열) */
		String refreshCookie() {
			return setCookie.map(c -> c.substring("sportive_rt=".length(), c.indexOf(';'))).orElse(null);
		}
	}

	private Res post(String path, String body, String cookie, String accessToken) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(20))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
		if (cookie != null) {
			b.header("Cookie", "sportive_rt=" + cookie);
		}
		if (accessToken != null) {
			b.header("Authorization", "Bearer " + accessToken);
		}
		return send(b.build());
	}

	private Res get(String path, String accessToken) throws Exception {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(20))
				.header("Authorization", "Bearer " + accessToken).GET().build());
	}

	private Res send(HttpRequest req) throws Exception {
		HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
		JsonNode body = r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body());
		Optional<String> cookie = r.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("sportive_rt=")).findFirst();
		return new Res(r.statusCode(), body, cookie);
	}

	private Res login() throws Exception {
		return post("/auth/login", JSON.writeValueAsString(Map.of("loginId", member.loginId(), "password", TestData.PASSWORD)), null, null);
	}

	private int liveTokens() {
		return data.count("SELECT count(*) FROM refresh_token WHERE member_id = :m AND revoked_at IS NULL AND used_at IS NULL",
				Map.of("m", member.memberId()));
	}

	@Test
	@DisplayName("로그인: Access 토큰(30분)은 본문, Refresh 토큰은 HttpOnly 쿠키(인증 API 경로 한정, 14일). DB 에는 해시만")
	void loginSetsCookie() throws Exception {
		Res r = login();
		assertThat(r.status()).isEqualTo(200);
		assertThat(r.body().path("accessToken").asString()).isNotBlank();
		assertThat(r.body().path("expiresIn").asLong()).isEqualTo(1800);
		assertThat(r.body().has("refreshToken")).isFalse();
		String cookie = r.setCookie().orElseThrow();
		assertThat(cookie).contains("HttpOnly", "Path=/api/v1/auth", "SameSite=Lax", "Max-Age=1209600");
		String raw = r.refreshCookie();
		assertThat(data.count("SELECT count(*) FROM refresh_token WHERE token_hash = :h", Map.of("h", raw))).isZero();
		assertThat(liveTokens()).isEqualTo(1);
	}

	@Test
	@DisplayName("IT-004: 갱신하면 새 토큰으로 회전, 이전 토큰을 다시 쓰면 401 + 그 회원의 토큰 전부 폐기")
	void rotationAndReuseDetection() throws Exception {
		String first = login().refreshCookie();
		Res refreshed = post("/auth/refresh", null, first, null);
		assertThat(refreshed.status()).isEqualTo(200);
		assertThat(refreshed.body().path("accessToken").asString()).isNotBlank();
		assertThat(refreshed.body().path("member").path("loginId").asString()).isEqualTo(member.loginId());
		String second = refreshed.refreshCookie();
		assertThat(second).isNotBlank().isNotEqualTo(first);

		Res reuse = post("/auth/refresh", null, first, null);
		assertThat(reuse.status()).isEqualTo(401);
		assertThat(reuse.code()).isEqualTo("REFRESH_TOKEN_INVALID");
		assertThat(reuse.refreshCookie()).isEmpty(); // 쿠키 삭제
		assertThat(liveTokens()).isZero();

		// 탈취 의심으로 정상 사용자의 최신 토큰도 폐기됨
		assertThat(post("/auth/refresh", null, second, null).status()).isEqualTo(401);
	}

	@Test
	@DisplayName("만료된 Access 토큰은 401 TOKEN_EXPIRED → Refresh 로 새 Access 토큰을 받아 다시 요청하면 200")
	void accessTokenExpiry() throws Exception {
		Res l = login();
		String access = l.body().path("accessToken").asString();
		assertThat(get("/members/me", access).status()).isEqualTo(200);

		clock.advance(Duration.ofMinutes(30));
		Res expired = get("/members/me", access);
		assertThat(expired.status()).isEqualTo(401);
		assertThat(expired.code()).isEqualTo("TOKEN_EXPIRED");

		Res refreshed = post("/auth/refresh", null, l.refreshCookie(), null);
		assertThat(get("/members/me", refreshed.body().path("accessToken").asString()).status()).isEqualTo(200);
	}

	@Test
	@DisplayName("위조 · 형식 오류 토큰은 TOKEN_EXPIRED 가 아니라 UNAUTHORIZED")
	void invalidAccessToken() throws Exception {
		Res r = get("/members/me", "abc.def.ghi");
		assertThat(r.status()).isEqualTo(401);
		assertThat(r.code()).isEqualTo("UNAUTHORIZED");
	}

	@Test
	@DisplayName("Refresh 토큰은 14일 뒤 만료")
	void refreshExpiry() throws Exception {
		String raw = login().refreshCookie();
		clock.advance(Duration.ofDays(14));
		assertThat(post("/auth/refresh", null, raw, null).code()).isEqualTo("REFRESH_TOKEN_INVALID");
	}

	@Test
	@DisplayName("로그아웃하면 이 기기의 Refresh 토큰 폐기, 쿠키가 없으면 401")
	void logout() throws Exception {
		String raw = login().refreshCookie();
		Res out = post("/auth/logout", null, raw, null);
		assertThat(out.status()).isEqualTo(204);
		assertThat(out.refreshCookie()).isEmpty();
		assertThat(post("/auth/refresh", null, raw, null).status()).isEqualTo(401);
		assertThat(post("/auth/refresh", null, null, null).code()).isEqualTo("REFRESH_TOKEN_INVALID");
	}

	@Test
	@DisplayName("모든 기기에서 로그아웃: 다른 기기(다른 계열)의 토큰도 폐기")
	void logoutAll() throws Exception {
		Res pc = login();
		String phone = login().refreshCookie();
		assertThat(liveTokens()).isEqualTo(2);
		assertThat(post("/auth/logout-all", null, null, pc.body().path("accessToken").asString()).status()).isEqualTo(204);
		assertThat(post("/auth/refresh", null, phone, null).status()).isEqualTo(401);
		assertThat(liveTokens()).isZero();
	}

	@Test
	@DisplayName("정지된 회원은 Refresh 로 갱신할 수 없다")
	void suspendedMember() throws Exception {
		String raw = login().refreshCookie();
		data.memberStatus(member.memberId(), "SUSPENDED");
		assertThat(post("/auth/refresh", null, raw, null).code()).isEqualTo("REFRESH_TOKEN_INVALID");
		assertThat(liveTokens()).isZero();
	}

	@Test
	@DisplayName("비밀번호를 바꾸면 모든 Refresh 토큰 폐기")
	void passwordChange() throws Exception {
		Res l = login();
		HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/members/me/password"))
				.header("Content-Type", "application/json").header("Authorization", "Bearer " + l.body().path("accessToken").asString())
				.method("PATCH", HttpRequest.BodyPublishers.ofString("{\"current\":\"Test1234!\",\"next\":\"Newpass12!\"}")).build();
		assertThat(send(req).status()).isEqualTo(204);
		assertThat(post("/auth/refresh", null, l.refreshCookie(), null).status()).isEqualTo(401);
	}
}
