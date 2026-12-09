package com.sportive.board;

import com.sportive.board.BoardDtos.InquiryDto;
import com.sportive.board.BoardDtos.InquiryRequest;
import com.sportive.board.BoardDtos.NoticeDto;
import com.sportive.board.BoardDtos.NoticeRequest;
import com.sportive.common.ApiException;
import com.sportive.common.Rules;
import com.sportive.member.MemberRepository;
import com.sportive.order.OrderService;
import com.sportive.security.AuthMember;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BoardService {

	private final NoticeRepository noticeRepository;
	private final InquiryRepository inquiryRepository;
	private final MemberRepository memberRepository;
	private final OrderService orderService;

	public BoardService(NoticeRepository noticeRepository, InquiryRepository inquiryRepository, MemberRepository memberRepository,
			OrderService orderService) {
		this.noticeRepository = noticeRepository;
		this.inquiryRepository = inquiryRepository;
		this.memberRepository = memberRepository;
		this.orderService = orderService;
	}

	/** 상단 고정 먼저, 최신순 */
	@Transactional(readOnly = true)
	public List<NoticeDto> notices() {
		return noticeRepository.findAllByOrderByPinnedDescCreatedAtDesc().stream().map(NoticeDto::from).toList();
	}

	@Transactional(readOnly = true)
	public List<InquiryDto> myInquiries(Long memberId) {
		return inquiryRepository.findMine(memberId).stream().map(InquiryDto::from).toList();
	}

	public InquiryDto createInquiry(AuthMember me, InquiryRequest req) {
		String title = Rules.trim(req.title());
		String content = Rules.trim(req.content());
		Rules.errors()
				.require(req.type() != null, "type", "문의 유형을 선택해 주세요.")
				.require(title.length() >= 2 && title.length() <= 100, "title", "제목은 2~100자입니다.")
				.require(content.length() >= 10 && content.length() <= 2000, "content", "내용은 10~2,000자입니다.")
				.throwIfAny();
		String orderNo = req.orderNo() == null || req.orderNo().isBlank() ? null : req.orderNo().trim();
		if (orderNo != null) {
			orderService.findOwn(me, orderNo);
		}
		Inquiry inquiry = new Inquiry(memberRepository.getReferenceById(me.memberId()), req.type(), title, content, orderNo, Instant.now());
		inquiryRepository.save(inquiry);
		return InquiryDto.from(inquiryRepository.findById(inquiry.getId()).orElseThrow());
	}

	// ── 관리자 ──

	@Transactional(readOnly = true)
	public List<InquiryDto> adminInquiries(Inquiry.Type type) {
		return inquiryRepository.findForAdmin(type).stream().map(InquiryDto::from).toList();
	}

	public void answer(Long inquiryId, String answer) {
		Inquiry i = inquiryRepository.findById(inquiryId).orElseThrow(() -> ApiException.notFound("INQUIRY_NOT_FOUND", "문의를 찾을 수 없습니다."));
		String text = Rules.trim(answer);
		if (text.length() < 2 || text.length() > 2000) {
			throw ApiException.validation("답변 내용을 입력해 주세요. (2~2,000자)", "answer", "2~2,000자");
		}
		i.answer(text, Instant.now());
	}

	private static void validateNotice(NoticeRequest req) {
		String title = Rules.trim(req.title());
		Rules.errors()
				.require(!title.isEmpty() && title.length() <= 100, "title", "제목은 1~100자입니다.")
				.require(!Rules.trim(req.content()).isEmpty(), "content", "내용을 입력해 주세요.")
				.throwIfAny();
	}

	public NoticeDto createNotice(NoticeRequest req) {
		validateNotice(req);
		Notice n = new Notice(req.title().trim(), req.content().trim(), Boolean.TRUE.equals(req.isPinned()), Instant.now());
		return NoticeDto.from(noticeRepository.save(n));
	}

	public NoticeDto updateNotice(Long noticeId, NoticeRequest req) {
		validateNotice(req);
		Notice n = noticeRepository.findById(noticeId).orElseThrow(() -> ApiException.notFound("NOTICE_NOT_FOUND", "공지를 찾을 수 없습니다."));
		n.setTitle(req.title().trim());
		n.setContent(req.content().trim());
		n.setPinned(Boolean.TRUE.equals(req.isPinned()));
		return NoticeDto.from(n);
	}

	public void deleteNotice(Long noticeId) {
		Notice n = noticeRepository.findById(noticeId).orElseThrow(() -> ApiException.notFound("NOTICE_NOT_FOUND", "공지를 찾을 수 없습니다."));
		noticeRepository.delete(n);
	}
}
