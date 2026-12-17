package com.sportive.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.sportive.support.IntegrationTestSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** TST-002: 빈 PostgreSQL 에 Flyway 마이그레이션 V1~V8 이 모두 적용되고 JPA 매핑 검증(ddl-auto=validate)을 통과한다 */
class MigrationIT extends IntegrationTestSupport {

	@Test
	@DisplayName("마이그레이션이 순서대로 모두 성공")
	void allApplied() {
		List<Map<String, Object>> rows = data.jdbc().queryForList(
				"SELECT version, success FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank", Map.of());
		assertThat(rows).extracting(r -> r.get("version")).containsExactly("1", "2", "3", "4", "5", "6", "7", "8");
		assertThat(rows).allSatisfy(r -> assertThat(r.get("success")).isEqualTo(true));
	}

	@Test
	@DisplayName("고도화로 추가한 테이블과 기본 카테고리 데이터")
	void tables() {
		for (String table : List.of("coupon", "member_coupon", "point_history", "wishlist", "restock_request", "notification", "member_address",
				"refresh_token")) {
			assertThat(data.count("SELECT count(*) FROM information_schema.tables WHERE table_name = :t", Map.of("t", table))).as(table).isEqualTo(1);
		}
		assertThat(data.count("SELECT count(*) FROM category WHERE depth = 1", Map.of())).isEqualTo(6);
		assertThat(data.count("SELECT count(*) FROM category WHERE depth = 2", Map.of())).isEqualTo(20);
	}
}
