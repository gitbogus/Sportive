package com.sportive.notification;

import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 알림함 (RST-003). 헤더 종 아이콘의 안 읽은 수, 알림 목록, 읽음 처리 */
@Service
public class NotificationService {

	public enum Type {
		RESTOCK, CLAIM
	}

	public record NotificationDto(Long notificationId, Type type, String title, String message, String linkUrl, boolean read,
			Instant createdAt) {
	}

	public record UnreadCount(int unread) {
	}

	private final NamedParameterJdbcTemplate jdbc;

	public NotificationService(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 호출하는 쪽 트랜잭션 안에서 알림을 만든다 (재고 변경이 롤백되면 알림도 없다) */
	@Transactional
	public void create(Long memberId, Type type, String title, String message, String linkUrl) {
		jdbc.update("""
				INSERT INTO notification (member_id, type, title, message, link_url)
				VALUES (:m, :type, :title, :message, :link)""",
				new MapSqlParameterSource("m", memberId).addValue("type", type.name()).addValue("title", title)
						.addValue("message", message).addValue("link", linkUrl));
	}

	@Transactional(readOnly = true)
	public PageResponse<NotificationDto> list(Long memberId, Integer page, Integer size) {
		var p = new MapSqlParameterSource("m", memberId);
		Long total = jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE member_id = :m", p, Long.class);
		PageResponse.Slice slice = PageResponse.Slice.of(page, size, 10, total == null ? 0 : total);
		p.addValue("limit", slice.size()).addValue("offset", slice.offset());
		return slice.wrap(jdbc.query("""
				SELECT notification_id, type, title, message, link_url, read_at, created_at FROM notification
				WHERE member_id = :m ORDER BY created_at DESC, notification_id DESC LIMIT :limit OFFSET :offset""", p,
				(rs, i) -> new NotificationDto(rs.getLong("notification_id"), Type.valueOf(rs.getString("type")), rs.getString("title"),
						rs.getString("message"), rs.getString("link_url"), rs.getObject("read_at") != null,
						rs.getObject("created_at", OffsetDateTime.class).toInstant())));
	}

	@Transactional(readOnly = true)
	public UnreadCount unread(Long memberId) {
		Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE member_id = :m AND read_at IS NULL",
				Map.of("m", memberId), Integer.class);
		return new UnreadCount(n == null ? 0 : n);
	}

	/** 본인 알림만 읽음 처리. 이미 읽은 알림이면 그대로 */
	@Transactional
	public UnreadCount read(Long memberId, Long notificationId) {
		List<Long> mine = jdbc.queryForList("SELECT notification_id FROM notification WHERE notification_id = :n AND member_id = :m",
				Map.of("n", notificationId, "m", memberId), Long.class);
		if (mine.isEmpty()) {
			throw ApiException.notFound("NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다.");
		}
		jdbc.update("UPDATE notification SET read_at = now() WHERE notification_id = :n AND read_at IS NULL", Map.of("n", notificationId));
		return unread(memberId);
	}

	@Transactional
	public UnreadCount readAll(Long memberId) {
		jdbc.update("UPDATE notification SET read_at = now() WHERE member_id = :m AND read_at IS NULL", Map.of("m", memberId));
		return new UnreadCount(0);
	}
}
