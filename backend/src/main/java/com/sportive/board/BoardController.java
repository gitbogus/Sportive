package com.sportive.board;

import com.sportive.board.BoardDtos.InquiryDto;
import com.sportive.board.BoardDtos.InquiryRequest;
import com.sportive.board.BoardDtos.NoticeDto;
import com.sportive.security.AuthMember;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BoardController {

	private final BoardService boardService;

	public BoardController(BoardService boardService) {
		this.boardService = boardService;
	}

	@GetMapping("/notices")
	public List<NoticeDto> notices() {
		return boardService.notices();
	}

	@GetMapping("/inquiries/me")
	public List<InquiryDto> myInquiries(@AuthenticationPrincipal AuthMember me) {
		return boardService.myInquiries(me.memberId());
	}

	@PostMapping("/inquiries")
	public ResponseEntity<InquiryDto> create(@AuthenticationPrincipal AuthMember me, @RequestBody InquiryRequest req) {
		return ResponseEntity.status(HttpStatus.CREATED).body(boardService.createInquiry(me, req));
	}
}
