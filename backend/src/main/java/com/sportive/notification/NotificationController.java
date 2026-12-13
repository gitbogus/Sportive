package com.sportive.notification;

import com.sportive.common.PageResponse;
import com.sportive.notification.NotificationService.NotificationDto;
import com.sportive.notification.NotificationService.UnreadCount;
import com.sportive.security.AuthMember;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 알림함 API (RST-003) — 로그인 필요 */
@RestController
public class NotificationController {

	private final NotificationService notificationService;

	public NotificationController(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@GetMapping("/notifications")
	public PageResponse<NotificationDto> list(@AuthenticationPrincipal AuthMember me, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return notificationService.list(me.memberId(), page, size);
	}

	@GetMapping("/notifications/unread-count")
	public UnreadCount unread(@AuthenticationPrincipal AuthMember me) {
		return notificationService.unread(me.memberId());
	}

	@PatchMapping("/notifications/{notificationId}/read")
	public UnreadCount read(@AuthenticationPrincipal AuthMember me, @PathVariable Long notificationId) {
		return notificationService.read(me.memberId(), notificationId);
	}

	@PatchMapping("/notifications/read-all")
	public UnreadCount readAll(@AuthenticationPrincipal AuthMember me) {
		return notificationService.readAll(me.memberId());
	}
}
