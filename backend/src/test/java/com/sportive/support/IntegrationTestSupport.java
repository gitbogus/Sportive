package com.sportive.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * DB 통합 테스트 공통 설정 (TST-002).
 * - Docker 가 있으면 Testcontainers 로 PostgreSQL 16 을 띄운다.
 * - 환경 변수 TEST_DB_URL 이 있으면 그 DB 를 쓴다 (Docker 가 없는 로컬 PC · Jenkins). 실행마다 DB 를 지우고 새로 만들어
 *   컨테이너와 같은 조건(빈 DB → Flyway 마이그레이션)에서 시작한다. 실수로 다른 DB 를 지우지 않도록 이름이 _test 로 끝나야 한다.
 * 시드 데이터와 배치는 끄고, 각 테스트가 필요한 데이터를 직접 만든다. 시계는 MutableClock 으로 바꿔 시간 경계를 검증한다.
 */
@Tag("integration")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "sportive.seed.enabled=false", "sportive.jobs.enabled=false", "logging.level.com.sportive=WARN" })
@Import(IntegrationTestSupport.ClockConfig.class)
public abstract class IntegrationTestSupport {

	private static final String URL = System.getenv("TEST_DB_URL");
	private static final String USER = env("TEST_DB_USERNAME", "postgres");
	private static final String PASSWORD = env("TEST_DB_PASSWORD", env("DB_PASSWORD", ""));
	private static final PostgreSQLContainer CONTAINER;

	static {
		if (URL == null || URL.isBlank()) {
			CONTAINER = new PostgreSQLContainer("postgres:16-alpine");
			CONTAINER.start();
		} else {
			CONTAINER = null;
			recreateDatabase(URL);
		}
	}

	@TestConfiguration
	static class ClockConfig {
		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock();
		}
	}

	@DynamicPropertySource
	static void datasource(DynamicPropertyRegistry r) {
		if (CONTAINER != null) {
			r.add("spring.datasource.url", CONTAINER::getJdbcUrl);
			r.add("spring.datasource.username", CONTAINER::getUsername);
			r.add("spring.datasource.password", CONTAINER::getPassword);
		} else {
			r.add("spring.datasource.url", () -> URL);
			r.add("spring.datasource.username", () -> USER);
			r.add("spring.datasource.password", () -> PASSWORD);
		}
	}

	@Autowired
	protected MutableClock clock;

	@Autowired
	protected TestData data;

	@AfterEach
	void resetClock() {
		clock.reset();
	}

	private static void recreateDatabase(String url) {
		int slash = url.lastIndexOf('/');
		String name = url.substring(slash + 1).replaceAll("\\?.*$", "");
		if (!name.matches("^[a-z0-9_]+_test$")) {
			throw new IllegalStateException("TEST_DB_URL 의 DB 이름은 _test 로 끝나야 합니다 (실행마다 지우고 새로 만듭니다): " + name);
		}
		String admin = url.substring(0, slash + 1) + "postgres";
		try (Connection c = DriverManager.getConnection(admin, USER, PASSWORD); Statement s = c.createStatement()) {
			s.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
			s.execute("CREATE DATABASE " + name + " ENCODING 'UTF8' TEMPLATE template0");
		} catch (Exception e) {
			throw new IllegalStateException("테스트 DB 를 만들 수 없습니다: " + name, e);
		}
	}

	private static String env(String key, String fallback) {
		String v = System.getenv(key);
		return v == null || v.isBlank() ? fallback : v;
	}
}
