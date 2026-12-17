"""TC-311 최근 본 상품 (고도화 v1.2 RCV-001 · RCV-002)

  - 기록이 없으면 메인에 '최근 본 상품' 영역이 없다.
  - 상품 상세를 보면 메인 영역에 최근에 본 순서대로 나온다 (다시 보면 맨 앞으로).
  - 판매 종료된 상품은 표시할 때 빠진다.
  - 마이페이지 탭에서 개별 삭제 · 전체 삭제, 전체 삭제 후 메인 영역은 다시 숨겨진다.
  - 서버에는 저장하지 않는다 (브라우저 저장소에만 상품 번호 저장).
"""

import json

from playwright.sync_api import Page, expect

from support import Api, Member, sign_in

KEY = "sportive.recentlyViewed"


def card_ids(section) -> list[int]:
    return [int(x) for x in section.get_by_test_id("product-card").evaluate_all("els => els.map((e) => e.dataset.productId)")]


def test_tc_311_최근_본_상품(page: Page, member: Member, admin_api: Api, make_product) -> None:
    a, b, c = (make_product(price=20_000) for _ in range(3))
    sign_in(page, member.token)

    # 1. 기록이 없으면 메인 영역이 없다
    page.goto("/")
    expect(page.get_by_test_id("main-best-section")).to_be_visible()
    expect(page.get_by_test_id("main-recent-section")).to_have_count(0)

    # 2. A → B → C → A 순서로 보면 A, C, B
    for p in (a, b, c, a):
        page.goto(f"/products/{p.product_id}")
        expect(page.get_by_test_id("product-detail")).to_be_visible()
    stored = json.loads(page.evaluate(f"localStorage.getItem('{KEY}')"))
    assert stored[:3] == [a.product_id, c.product_id, b.product_id]

    page.goto("/")
    recent = page.get_by_test_id("main-recent-section")
    expect(recent.get_by_test_id("product-card")).to_have_count(3)
    assert card_ids(recent) == [a.product_id, c.product_id, b.product_id]

    # 3. 판매 종료된 상품(C)은 빠진다 (저장소에는 남아 있어도 표시하지 않음)
    admin_api.set_product_status(c.product_id, "STOPPED")
    page.reload()
    expect(recent.get_by_test_id("product-card")).to_have_count(2)
    assert card_ids(recent) == [a.product_id, b.product_id]

    # 4. 마이페이지 탭: 개별 삭제 → 전체 삭제
    page.goto("/mypage?tab=recent")
    items = page.get_by_test_id("mypage-recent-item")
    expect(items).to_have_count(2)
    items.filter(has=page.locator(f'[data-product-id="{a.product_id}"]')).first.get_by_test_id("mypage-recent-remove-btn").click()
    expect(items).to_have_count(1)
    assert a.product_id not in json.loads(page.evaluate(f"localStorage.getItem('{KEY}')"))
    page.once("dialog", lambda d: d.accept())
    page.get_by_test_id("mypage-recent-clear-btn").click()
    expect(page.get_by_test_id("mypage-recent-empty")).to_be_visible()

    page.goto("/")
    expect(page.get_by_test_id("main-best-section")).to_be_visible()
    expect(page.get_by_test_id("main-recent-section")).to_have_count(0)
