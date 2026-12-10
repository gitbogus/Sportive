"""TC-004 일반회원 로그인 → 헤더에 회원명 표시

API 로 가입시킨 이 테스트 전용 회원으로 로그인 화면에서 로그인하면
  - 로그인 API 가 200, 권한 USER
  - 메인(/)으로 이동하고 헤더에 '회원명님'·로그아웃이 보이며 로그인 링크·관리자 링크는 없다.
"""

import re

from playwright.sync_api import Page, expect

from support import Member


def test_tc_004_일반회원_로그인_후_헤더에_회원명_표시(page: Page, member: Member) -> None:
    # 1. 로그인 전 헤더: 로그인 링크
    page.goto("/login")
    expect(page.get_by_role("heading", name="로그인", level=1)).to_be_visible()
    expect(page.get_by_test_id("header-login-link")).to_be_visible()
    expect(page.get_by_test_id("header-member-name")).to_have_count(0)

    # 2. 아이디·비밀번호 입력 후 로그인
    page.get_by_label("아이디").fill(member.login_id)
    page.get_by_label("비밀번호").fill(member.password)
    with page.expect_response(lambda r: r.url.endswith("/api/v1/auth/login") and r.request.method == "POST") as info:
        page.get_by_role("button", name="로그인").click()
    login = info.value
    assert login.status == 200, f"로그인 API 응답 {login.status}"
    assert login.json()["member"]["role"] == "USER"
    assert login.json()["member"]["loginId"] == member.login_id

    # 3. 일반회원은 메인으로 이동하고 헤더에 회원명이 보인다
    expect(page).to_have_url(re.compile(r"^[^?#]+://[^/]+/?$"))
    header = page.get_by_role("navigation", name="회원 메뉴")
    expect(header.get_by_test_id("header-member-name")).to_have_text(f"{member.name}님")
    expect(header.get_by_role("button", name="로그아웃")).to_be_visible()
    expect(header.get_by_test_id("header-login-link")).to_have_count(0)
    expect(header.get_by_test_id("header-admin-link")).to_have_count(0)

    # 새로고침해도 로그인 상태가 유지된다 (저장된 토큰으로 /members/me 조회)
    page.reload()
    expect(page.get_by_test_id("header-member-name")).to_have_text(f"{member.name}님")
