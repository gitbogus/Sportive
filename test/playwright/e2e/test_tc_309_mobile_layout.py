"""TC-309 모바일 375px 레이아웃 (고도화 v1.2 UX-007)

  - 주요 화면에 가로 스크롤이 없다.
  - 헤더 회원 메뉴(이름·로그아웃·고객센터)는 숨겨지고 ☰ 메뉴 안에 들어간다.
  - 마이페이지 메뉴는 가로로 넘기는 탭, 적립금 내역 표는 카드형으로 바뀐다.
"""

import pytest
from playwright.sync_api import Page, expect

from support import Member, sign_in

PAGES = ["/", "/products", "/cart", "/mypage", "/mypage?tab=points", "/mypage?tab=wishlist", "/mypage?tab=addresses", "/support"]


@pytest.fixture
def browser_context_args(browser_context_args: dict) -> dict:
    return {**browser_context_args, "viewport": {"width": 375, "height": 812}, "is_mobile": True, "has_touch": True}


def test_tc_309_모바일_375px(page: Page, member: Member) -> None:
    sign_in(page, member.token)

    # 1. 가로 스크롤 없음
    for path in PAGES:
        page.goto(path)
        page.wait_for_load_state("networkidle")
        width = page.evaluate("document.documentElement.scrollWidth")
        assert width <= 375, f"{path} 가로 스크롤 발생 (scrollWidth {width}px)"

    # 2. 헤더: 회원 메뉴는 ☰ 메뉴 안으로
    page.goto("/")
    expect(page.get_by_test_id("header-member-name")).to_be_hidden()
    expect(page.get_by_test_id("header-support-link")).to_be_hidden()
    expect(page.get_by_test_id("mobile-account-menu")).to_be_hidden()
    page.get_by_role("button", name="카테고리 메뉴").click()
    menu = page.get_by_test_id("mobile-account-menu")
    expect(menu).to_be_visible()
    expect(menu.get_by_test_id("mobile-mypage-link")).to_contain_text(f"{member.name}님")
    expect(menu.get_by_test_id("mobile-logout-btn")).to_be_visible()

    # 3. 마이페이지 메뉴는 한 줄 가로 탭
    page.goto("/mypage?tab=points")
    tabs = [page.get_by_test_id(f"mypage-tab-{t}") for t in ("orders", "coupons", "points")]
    tops = {round(t.bounding_box()["y"]) for t in tabs}
    assert len(tops) == 1, f"마이페이지 탭이 한 줄이 아님: {tops}"

    # 4. 적립금 내역은 카드형 (표 머리글 숨김, 칸마다 이름표)
    table = page.get_by_test_id("mypage-point-history")
    expect(table.locator("thead")).to_be_hidden()
    first_cell = table.locator("tbody td").first
    assert page.evaluate("(el) => getComputedStyle(el, '::before').content", first_cell.element_handle()) == '"일시"'
