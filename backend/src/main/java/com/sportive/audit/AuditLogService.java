package com.sportive.audit;

import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.security.AuthMember;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 관리자 작업 로그 (ADM-009 · ADM-010, BR-032).
 * 작업과 <b>같은 트랜잭션</b>에서 기록한다 — 작업이 실패해 롤백되면 로그도 남지 않고, 로그를 못 쓰면 작업도 롤백된다.
 * 테이블은 DB 트리거로 UPDATE · DELETE 를 막아 수정 · 삭제할 수 없다.
 */
@Service
public class AuditLogService {

	public enum TargetType {
		PRODUCT, STOCK, ORDER, CLAIM, MEMBER, COUPON, POINT
	}

	public record AuditLogDto(Long logId, Long adminId, String adminLoginId, String action, TargetType targetType, String targetId,
			String summary, JsonNode before, JsonNode after, Instant createdAt) {
	}

	private static final int MAX_DAYS = 366;

	private final NamedParameterJdbcTemplate jdbc;
	private final JsonMapper json = JsonMapper.builder().build();

	public AuditLogService(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * 기록. before · after 는 바뀐 값만 담은 Map 이나 record (null 이면 기록하지 않음).
	 * 호출하는 쪽의 트랜잭션이 반드시 있어야 한다.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuthMember admin, String action, TargetType targetType, Object targetId, String summary, Object before, Object after) {
		jdbc.update("""
				INSERT INTO admin_audit_log (admin_id, admin_login_id, action, target_type, target_id, summary, before_json, after_json)
				VALUES (:adminId, :loginId, :action, :type, :targetId, :summary, CAST(:before AS jsonb), CAST(:after AS jsonb))
				""", new MapSqlParameterSource("adminId", admin.memberId())
				.addValue("loginId", admin.loginId())
				.addValue("action", action)
				.addValue("type", targetType.name())
				.addValue("targetId", String.valueOf(targetId))
				.addValue("summary", summary.length() > 200 ? summary.substring(0, 200) : summary)
				.addValue("before", toJson(before))
				.addValue("after", toJson(after)));
	}

	private String toJson(Object value) {
		return value == null ? null : json.writeValueAsString(value);
	}

	/** ADM-010: 기간(서울 날짜, 최대 1년) · 작업자 아이디 · 대상 유형 · 대상 ID 필터, 최신순 */
	@Transactional(readOnly = true)
	public PageResponse<AuditLogDto> list(LocalDate from, LocalDate to, String adminLoginId, TargetType targetType, String targetId,
			Integer page, Integer size) {
		LocalDate end = to == null ? Rules.today() : to;
		LocalDate start = from == null ? end.minusDays(29) : from;
		if (start.isAfter(end)) {
			throw ApiException.validation("시작일이 종료일보다 늦을 수 없습니다.", "from", "시작일 > 종료일");
		}
		if (ChronoUnit.DAYS.between(start, end) > MAX_DAYS) {
			throw ApiException.validation("조회 기간은 최대 1년입니다.", "to", "최대 366일");
		}
		List<String> where = new ArrayList<>(List.of("created_at >= :from", "created_at < :to"));
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("from", Timestamp.from(start.atStartOfDay(Rules.SEOUL).toInstant()))
				.addValue("to", Timestamp.from(end.plusDays(1).atStartOfDay(Rules.SEOUL).toInstant()));
		String admin = Rules.trim(adminLoginId);
		if (!admin.isEmpty()) {
			where.add("admin_login_id = :admin");
			params.addValue("admin", admin);
		}
		if (targetType != null) {
			where.add("target_type = :type");
			params.addValue("type", targetType.name());
		}
		String target = Rules.trim(targetId);
		if (!target.isEmpty()) {
			where.add("target_id = :target");
			params.addValue("target", target);
		}
		String cond = " WHERE " + String.join(" AND ", where);
		Long total = jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log" + cond, params, Long.class);
		PageResponse.Slice slice = PageResponse.Slice.of(page, size, 20, total == null ? 0 : total);
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<AuditLogDto> rows = jdbc.query("""
				SELECT log_id, admin_id, admin_login_id, action, target_type, target_id, summary,
				       before_json::text AS before_json, after_json::text AS after_json, created_at
				FROM admin_audit_log""" + cond + " ORDER BY created_at DESC, log_id DESC LIMIT :limit OFFSET :offset", params,
				(rs, i) -> new AuditLogDto(rs.getLong("log_id"), rs.getLong("admin_id"), rs.getString("admin_login_id"), rs.getString("action"),
						TargetType.valueOf(rs.getString("target_type")), rs.getString("target_id"), rs.getString("summary"),
						parse(rs.getString("before_json")), parse(rs.getString("after_json")),
						rs.getObject("created_at", OffsetDateTime.class).toInstant()));
		return slice.wrap(rows);
	}

	private JsonNode parse(String text) {
		return text == null ? null : json.readTree(text);
	}
}
