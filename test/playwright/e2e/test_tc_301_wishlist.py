"""TC-301 찜 추가·해제 (고도화 v1.2 WSH-001 ~ WSH-003)

  - 비회원이 상품 상세의 하트를 누르면 로그인 화면으로 가고, 로그인하면 그 상품으로 돌아온다.
  - 하트를 누르면 채워지고 찜 수가 1 늘어난다. 상품 목록 카드의 하트도 채워져 있다.
  - 마이페이지 '찜한 상품'에 보이고, 삭제하면 빈 목록이 된다. API·DB 에도 반영된다.
"""

import re

from playwright.sync_api import Page, expect

from support import Member


def test_tc_301_찜_추가_해제(page: Page, member: Member, make_product, db) -> None:
    product = make_product(price=88_000)

    # 1. 비회원: 하트 → 로그인 → 상품 상세로 복귀
    page.goto(f"/products/{product.product_id}")
    heart = page.get_by_test_id("product-wish-btn")
    expect(page.get_by_test_id("product-wish-count")).to_have_text("0")
    heart.click()
    expect(page).to_have_url(re.compile(r"/login$"))
    page.get_by_label("아이디").fill(member.login_id)
    page.get_by_label("비밀번호").fill(member.password)
    page.get_by_role("button", name="로그인").click()
    expect(page).to_have_url(re.compile(rf"/products/{product.product_id}$"))

    # 2. 찜하기 → 하트 채움, 찜 수 1
    expect(heart).to_have_attribute("aria-pressed", "false")
    with page.expect_response(lambda r: r.url.endswith(f"/wishlist/{product.product_id}") and r.request.method == "PUT") as info:
        heart.click()
    assert info.value.status == 200 and info.value.json()["wished"] is True
    expect(heart).to_have_attribute("aria-pressed", "true")
    expect(heart).to_have_accessible_name("찜 해제")
    expect(page.get_by_test_id("product-wish-count")).to_have_text("1")
    assert member.api.wishlist_ids() == [product.product_id]

    # 3. 상품 목록 카드의 하트도 채워져 있다
    page.goto(f"/products?q={product.name}")
    card = page.locator(".product-card-wrap").filter(has=page.locator(f'[data-product-id="{product.product_id}"]'))
    expect(card.get_by_test_id("product-card-wish-btn")).to_have_attribute("aria-pressed", "true")

    # 4. 마이페이지 찜한 상품 → 삭제
    page.goto("/mypage?tab=wishlist")
    items = page.get_by_test_id("mypage-wish-item")
    expect(items).to_have_count(1)
    expect(items.first.get_by_test_id("mypage-wish-name")).to_have_text(product.name)
    items.first.get_by_test_id("mypage-wish-remove-btn").click()
    expect(page.get_by_test_id("mypage-wishlist-empty")).to_be_visible()
    assert member.api.wishlist_ids() == []
    assert member.api.product(product.product_id)["wishCount"] == 0

    if db is not None:
        assert db.row("SELECT COUNT(*) AS n FROM wishlist WHERE member_id = %s", member.member_id)["n"] == 0
        assert db.row("SELECT wish_count FROM product WHERE product_id = %s", product.product_id)["wish_count"] == 0
