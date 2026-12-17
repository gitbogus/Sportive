package com.sportive.audit;

import com.sportive.audit.AuditLogService.AuditLogDto;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.common.PageResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** ADM-010 작업 로그 조회 (/admin/** 는 ADMIN 만). 수정 · 삭제 API 는 두지 않는다 (BR-032) */
@RestController
public class AuditLogController {

	private final AuditLogService auditLogService;

	public AuditLogController(AuditLogService auditLogService) {
		this.auditLogService = auditLogService;
	}

	@GetMapping("/admin/audit-logs")
	public PageResponse<AuditLogDto> list(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) String admin, @RequestParam(required = false) TargetType targetType,
			@RequestParam(required = false) String targetId, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return auditLogService.list(from, to, admin, targetType, targetId, page, size);
	}
}
