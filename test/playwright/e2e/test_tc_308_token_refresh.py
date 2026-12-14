"""TC-308 토큰 자동 갱신 (고도화 v1.2 MEM-011 · MEM-004 · BR-026)

  - 로그인하면 Access 토큰(30분)은 화면이, Refresh 토큰은 HttpOnly 쿠키(JS 로 읽을 수 없음)가 가진다.
  - Access 토큰이 더는 통하지 않는 상태(만료 · 무효)에서 화면을 이동해도 로그아웃되지 않는다:
    API 가 401 을 주면 화면이 Refresh 쿠키로 한 번 갱신하고 원래 요청을 다시 보낸다.
    마이페이지처럼 요청 여러 개가 한꺼번에 실패해도 갱신 요청은 1번만 나간다 (Refresh 토큰 재사용 탐지에 걸리지 않게).
  - "모든 기기에서 로그아웃" 을 누르면 로그인 화면으로 가고, 쓰던 Refresh 토큰으로는 더 이상 갱신할 수 없다.
  (서버의 실제 30분 만료 · TOKEN_EXPIRED 응답은 JUnit 통합 테스트 RefreshTokenIT 에서 고정 시계로 확인)
"""

import re

from playwright.sync_api import Page, expect

from support import TOKEN_KEY, Api, Member


def test_tc_308_토큰_자동_갱신(page: Page, member: Member, api: Api) -> None:
    # 1. 로그인 → Refresh 토큰은 HttpOnly 쿠키
    page.goto("/login")
    page.get_by_label("아이디").fill(member.login_id)
    page.get_by_label("비밀번호").fill(member.password)
    with page.expect_response(lambda r: r.url.endswith("/auth/login")) as login:
        page.get_by_role("button", name="로그인").click()
    assert login.value.json()["expiresIn"] == 1800
    assert "refreshToken" not in login.value.json()
    expect(page.get_by_test_id("header-member-name")).to_have_text(f"{member.name}님")

    cookie = next(c for c in page.context.cookies() if c["name"] == "sportive_rt")
    assert cookie["httpOnly"] is True
    assert cookie["path"] == "/api/v1/auth"
    assert page.evaluate("document.cookie").find("sportive_rt") == -1  # JS 에서 보이지 않는다

    # 2. Access 토큰을 통하지 않는 값으로 바꾼 뒤 화면 이동
    old = page.evaluate(f"localStorage.getItem('{TOKEN_KEY}')")
    broken = old[:-4] + ("AAAA" if not old.endswith("AAAA") else "BBBB")
    page.evaluate(f"localStorage.setItem('{TOKEN_KEY}', '{broken}')")
    refreshes: list[int] = []
    page.on("response", lambda r: refreshes.append(r.status) if r.url.endswith("/auth/refresh") else None)

    page.goto("/mypage?tab=points")

    # 로그아웃되지 않고 화면이 정상으로 뜬다 (회원 정보 · 주문 · 적립금 요청이 모두 갱신 뒤 재시도로 성공)
    expect(page).to_have_url(re.compile(r"/mypage\?tab=points$"))
    expect(page.get_by_test_id("header-member-name")).to_have_text(f"{member.name}님")
    expect(page.get_by_test_id("mypage-point-balance")).to_be_visible()
    assert refreshes == [200], f"갱신 요청은 1번만: {refreshes}"
    renewed = page.evaluate(f"localStorage.getItem('{TOKEN_KEY}')")
    assert renewed != broken  # 같은 초에 다시 발급되면 처음 토큰과 같은 값일 수 있다
    assert api.as_token(renewed).call("GET", "/members/me")["loginId"] == member.login_id

    # Refresh 쿠키도 새 값으로 바뀌었다 (회전)
    rotated = next(c for c in page.context.cookies() if c["name"] == "sportive_rt")["value"]
    assert rotated != cookie["value"]

    # 3. 모든 기기에서 로그아웃 → 로그인 화면, 쓰던 Refresh 토큰은 폐기
    page.goto("/mypage?tab=profile")
    page.once("dialog", lambda d: d.accept())
    with page.expect_response(lambda r: r.url.endswith("/auth/logout-all")) as out:
        page.get_by_test_id("mypage-logout-all-btn").click()
    assert out.value.status == 204
    expect(page).to_have_url(re.compile(r"/login$"))
    expect(page.get_by_test_id("header-member-name")).to_have_count(0)
    assert not [c for c in page.context.cookies() if c["name"] == "sportive_rt"]  # 쿠키 삭제됨
    # 브라우저 쿠키 저장소(이제 비어 있음)를 쓰는 요청으로 예전 토큰만 보낸다
    res = page.request.post("/api/v1/auth/refresh", headers={"Cookie": f"sportive_rt={rotated}"})
    assert res.status == 401 and res.json()["code"] == "REFRESH_TOKEN_INVALID"
