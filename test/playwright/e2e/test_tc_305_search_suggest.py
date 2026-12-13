"""TC-305 검색 자동완성 (고도화 v1.2 UX-001)

  - 1자만 입력하면 추천 목록이 나오지 않는다.
  - 2자 이상 입력하면 상품명이 일치하는 추천이 나오고(일치 부분 강조), ↓↓ + Enter 로 두 번째 상품 상세로 간다.
  - 추천을 고르지 않고 Enter 를 누르면 검색 결과 화면으로 간다.
"""

import re

from playwright.sync_api import Page, expect


def test_tc_305_검색_자동완성(page: Page, make_product, suffix: str) -> None:
    keyword = f"자동완성{suffix}"
    first = make_product(name=f"{keyword} 러닝화", price=70_000)
    second = make_product(name=f"{keyword} 트레이너", price=60_000)

    page.goto("/")
    box = page.get_by_role("search").get_by_role("searchbox", name="상품 검색")

    # 1. 1자 → 추천 없음
    box.fill("자")
    page.wait_for_timeout(600)  # 300ms 지연 + 응답 대기
    expect(page.get_by_test_id("search-suggest")).to_have_count(0)

    # 2. 2자 이상 → 두 상품 추천
    with page.expect_response(lambda r: "/products/suggest" in r.url) as info:
        box.fill(keyword)
    assert info.value.status == 200
    items = page.get_by_test_id("search-suggest-item")
    expect(items).to_have_count(2)
    expect(items.filter(has_text=first.name)).to_have_count(1)
    expect(items.first.locator("mark")).to_have_text(keyword)

    # 3. ↓ ↓ Enter → 두 번째 추천의 상품 상세
    second_text = items.nth(1).inner_text()
    box.press("ArrowDown")
    box.press("ArrowDown")
    expect(items.nth(1)).to_have_attribute("aria-selected", "true")
    box.press("Enter")
    target = first if first.name in second_text else second
    expect(page).to_have_url(re.compile(rf"/products/{target.product_id}$"))
    expect(page.get_by_test_id("product-detail-name")).to_have_text(target.name)

    # 4. 추천을 고르지 않고 Enter → 검색 결과
    box.fill(keyword)
    expect(items).to_have_count(2)
    box.press("Enter")
    expect(page).to_have_url(re.compile(r"/products\?q="))
    expect(page.get_by_test_id("product-list-total")).to_contain_text("2")
