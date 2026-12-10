"""TC-005 상품 검색 및 상세 조회 → 등록한 상품이 검색됨

관리자 API 로 이름에 고유 접미어가 들어간 상품을 등록해 두고
  - 헤더 검색창에 접미어로 검색하면 그 상품 한 개만 나온다.
  - 상품 카드를 누르면 상세 화면에 이름·브랜드·가격·옵션·재고가 등록한 값대로 보인다.
"""

import re

from playwright.sync_api import Page, expect

from support import Member, sign_in, won


def test_tc_005_상품_검색_및_상세_조회(page: Page, member: Member, make_product, suffix: str) -> None:
    product = make_product(price=72_000, options=[("260", "블랙", 100), ("270", "블랙", 100), ("260", "화이트", 5)])
    sign_in(page, member.token)

    # 1. 헤더 검색창에 검색어 입력 → 검색 결과 화면
    page.goto("/")
    expect(page.get_by_test_id("header-member-name")).to_have_text(f"{member.name}님")
    search = page.get_by_role("search")
    search.get_by_role("searchbox", name="상품 검색").fill(suffix)
    with page.expect_response(lambda r: "/api/v1/products?" in r.url and f"q={suffix}" in r.url) as info:
        search.get_by_role("button", name="검색").click()
    assert info.value.status == 200

    expect(page).to_have_url(re.compile(rf"/products\?q={suffix}$"))
    expect(page.get_by_test_id("product-list-title")).to_have_text(f"'{suffix}' 검색 결과")
    expect(page.get_by_test_id("product-list-total")).to_contain_text("총 1개")

    # 2. 등록한 상품이 검색된다
    cards = page.get_by_test_id("product-card")
    expect(cards).to_have_count(1)
    card = cards.first
    expect(card).to_have_attribute("data-product-id", str(product.product_id))
    expect(card.get_by_test_id("product-card-name")).to_have_text(product.name)
    expect(card.get_by_test_id("product-card-price")).to_have_text(won(72_000))
    expect(card.get_by_test_id("product-card-soldout-badge")).to_have_count(0)

    # 3. 상세 화면
    card.click()
    expect(page).to_have_url(re.compile(rf"/products/{product.product_id}$"))
    detail = page.get_by_test_id("product-detail")
    expect(detail.get_by_role("heading", level=1)).to_have_text(product.name)
    expect(detail.get_by_test_id("product-detail-brand")).to_have_text("SPORTIVE")
    expect(detail.get_by_test_id("product-detail-price")).to_have_text(won(72_000))
    expect(detail).to_contain_text(f"상품 코드 {product.code}")

    colors = detail.get_by_role("group", name="색상 선택").get_by_role("button")
    sizes = detail.get_by_role("group", name="사이즈 선택").get_by_role("button")
    expect(colors).to_have_text(["블랙", "화이트"])
    expect(sizes).to_have_text(["260", "270"])

    # 옵션을 고르면 그 옵션의 재고가 보인다 (10개 이하는 '품절 임박')
    colors.filter(has_text="블랙").click()
    sizes.filter(has_text="270").click()
    expect(detail.get_by_test_id("product-detail-stock")).to_have_text("재고 100개")
    colors.filter(has_text="화이트").click()
    expect(sizes.filter(has_text="270")).to_be_disabled()  # 화이트에는 270 옵션이 없다
    sizes.filter(has_text="260").click()
    expect(detail.get_by_test_id("product-detail-stock")).to_have_text("품절 임박 · 5개 남음")
    expect(detail.get_by_test_id("product-detail-total")).to_have_text(won(72_000))
