package com.sportive.security;

import com.sportive.member.Member;

/** 인증된 회원 — 컨트롤러에서 @AuthenticationPrincipal 로 받는다. */
public record AuthMember(Long memberId, String loginId, Member.Role role) {

	public boolean isAdmin() {
		return role == Member.Role.ADMIN;
	}
}
