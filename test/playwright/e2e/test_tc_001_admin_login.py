"""TC-001 관리자 로그인 → 관리자 대시보드 진입

기획서 6-2. 핵심 E2E 시나리오 — 상품 구매 전체 흐름의 첫 단계.
셀렉터는 기획서 3-5 규칙대로 get_by_role/get_by_label → get_by_test_id 순서로 쓴다.
"""

import os
import re

from playwright.sync_api import Page, expect

ADMIN_ID = os.environ.get("ADMIN_LOGIN_ID", "admin")
PASSWORD = os.environ.get("TEST_PASSWORD", "Test1234!")

ADMIN_MENU = ["대시보드", "상품 관리", "재고 관리", "주문 관리", "쿠폰 관리", "회원 관리", "매출 관리", "게시판 관리", "작업 로그"]


def test_tc_001_관리자_로그인_후_대시보드_진입(page: Page) -> None:
    # 1. 로그인 화면으로 이동
    page.goto("/login")
    expect(page.get_by_role("heading", name="로그인", level=1)).to_be_visible()

    # 2. 관리자 아이디·비밀번호 입력 후 로그인 — 로그인·대시보드 API 응답도 함께 확인
    page.get_by_label("아이디").fill(ADMIN_ID)
    page.get_by_label("비밀번호").fill(PASSWORD)

    with page.expect_response(lambda r: r.url.endswith("/api/v1/admin/dashboard")) as dashboard_info:
        with page.expect_response(
            lambda r: r.url.endswith("/api/v1/auth/login") and r.request.method == "POST"
        ) as login_info:
            page.get_by_role("button", name="로그인").click()

        login = login_info.value
        assert login.status == 200, f"로그인 API 응답 {login.status}"
        assert login.json()["member"]["role"] == "ADMIN", "로그인한 계정이 관리자가 아님"

    assert dashboard_info.value.status == 200, f"대시보드 API 응답 {dashboard_info.value.status}"

    # 3. 관리자 대시보드 진입 확인 — 관리자는 로그인 후 /admin 으로 이동한다
    expect(page).to_have_url(re.compile(r"/admin/?$"))
    expect(page.get_by_test_id("admin-dashboard")).to_be_visible()
    expect(page.get_by_role("heading", name="대시보드", level=1)).to_be_visible()

    # 관리자 메뉴: 9개 메뉴가 있고 (고도화 v1.2 작업 로그 추가로 8 → 9) "대시보드"가 현재 메뉴로 선택되어 있다
    nav = page.get_by_role("navigation", name="관리자 메뉴")
    expect(nav.get_by_role("link")).to_have_text(ADMIN_MENU)
    expect(nav.get_by_role("link", name="대시보드")).to_have_attribute("aria-current", "page")

    # 운영 현황 카드에 값이 채워져 있다 (데이터에 따라 바뀌므로 형식만 확인)
    expect(page.get_by_test_id("admin-dashboard-sales-today")).to_have_text(re.compile(r"[\d,]+원"))
    expect(page.get_by_test_id("admin-dashboard-orders-today")).to_have_text(re.compile(r"^[\d,]+건$"))
    expect(page.get_by_test_id("admin-dashboard-member-count")).to_have_text(re.compile(r"^[\d,]+명$"))
    expect(page.get_by_test_id("admin-dashboard-product-count")).to_have_text(re.compile(r"[\d,]+\s*/\s*[\d,]+"))
    expect(page.get_by_test_id("admin-dashboard-recent-orders")).to_be_visible()
    expect(page.get_by_test_id("admin-dashboard-low-stock")).to_be_visible()

    # 사이드바에 로그인한 관리자 아이디가 보인다
    expect(page.get_by_text(f"({ADMIN_ID})")).to_be_visible()
