package com.sportive.board;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public final class BoardDtos {

	private BoardDtos() {
	}

	public record NoticeDto(Long noticeId, String title, String content, @JsonProperty("isPinned") boolean isPinned, Instant createdAt) {
		public static NoticeDto from(Notice n) {
			return new NoticeDto(n.getId(), n.getTitle(), n.getContent(), n.isPinned(), n.getCreatedAt());
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record InquiryDto(Long inquiryId, Long memberId, String memberLoginId, Inquiry.Type type, String title, String content,
			String orderNo, String answer, Instant answeredAt, Inquiry.Status status, Instant createdAt) {
		public static InquiryDto from(Inquiry i) {
			return new InquiryDto(i.getId(), i.getMember().getId(), i.getMember().getLoginId(), i.getType(), i.getTitle(), i.getContent(),
					i.getOrderNo(), i.getAnswer(), i.getAnsweredAt(), i.getStatus(), i.getCreatedAt());
		}
	}

	public record InquiryRequest(Inquiry.Type type, String title, String content, String orderNo) {
	}

	public record NoticeRequest(String title, String content, @JsonProperty("isPinned") Boolean isPinned) {
	}

	public record AnswerRequest(String answer) {
	}
}
