"""TC-006 장바구니에 상품 추가 → 배지 수량 증가

빈 장바구니의 회원이 상품 상세에서 옵션을 골라 장바구니에 담으면
  - 담기 API 가 201, 안내 메시지가 뜨고 헤더 장바구니 배지가 0 → 1 이 된다.
  - 다른 옵션을 담으면 2, 같은 옵션을 다시 담으면 품목 수(배지)는 그대로이고 수량만 합산된다.
  - 장바구니 화면·API 에 담은 옵션과 수량이 그대로 있다.
"""

from playwright.sync_api import Page, expect

from support import Member, sign_in, won


def add_to_cart(page: Page, color: str, size: str, quantity: int) -> None:
    detail = page.get_by_test_id("product-detail")
    detail.get_by_role("group", name="색상 선택").get_by_role("button", name=color).click()
    detail.get_by_role("group", name="사이즈 선택").get_by_role("button", name=size).click()
    # 수량은 앞에서 고른 값이 남아 있으므로 현재 값에서 맞춘다
    value = detail.get_by_test_id("product-detail-qty-value")
    diff = quantity - int(value.inner_text())
    for _ in range(abs(diff)):
        detail.get_by_role("button", name="수량 증가" if diff > 0 else "수량 감소").click()
    expect(value).to_have_text(str(quantity))

    with page.expect_response(lambda r: r.url.endswith("/api/v1/cart-items") and r.request.method == "POST") as info:
        detail.get_by_role("button", name="장바구니").click()
    assert info.value.status == 201, f"장바구니 담기 API 응답 {info.value.status}: {info.value.text()}"
    expect(page.get_by_test_id("toast").last).to_have_text("장바구니에 상품을 담았습니다.")


def test_tc_006_장바구니_추가_후_배지_수량_증가(page: Page, member: Member, make_product) -> None:
    product = make_product(price=45_000, options=[("260", "블랙", 100), ("270", "블랙", 100)])
    sign_in(page, member.token)

    page.goto(f"/products/{product.product_id}")
    expect(page.get_by_test_id("product-detail-name")).to_have_text(product.name)
    cart_link = page.get_by_test_id("header-cart-link")
    badge = page.get_by_test_id("header-cart-count")
    expect(badge).to_have_text("0")

    # 1. 블랙/260 2개 담기 → 배지 1
    add_to_cart(page, "블랙", "260", 2)
    expect(badge).to_have_text("1")
    expect(cart_link).to_have_accessible_name("장바구니 1개")

    # 2. 다른 옵션(블랙/270) 1개 담기 → 배지 2
    add_to_cart(page, "블랙", "270", 1)
    expect(badge).to_have_text("2")

    # 3. 같은 옵션(블랙/260)을 1개 더 담으면 품목 수는 그대로, 수량은 2 → 3
    add_to_cart(page, "블랙", "260", 1)
    expect(badge).to_have_text("2")

    # 4. 장바구니 화면
    cart_link.click()
    expect(page.get_by_role("heading", name="장바구니", level=1)).to_be_visible()
    items = page.get_by_test_id("cart-item")
    expect(items).to_have_count(2)
    for color, size, qty in [("블랙", "260", 3), ("블랙", "270", 1)]:
        item = items.filter(has_text=f"{color} / {size}")
        expect(item).to_have_attribute("data-option-id", str(product.option(color, size)["optionId"]))
        expect(item).to_contain_text(product.name)
        expect(item.get_by_test_id("cart-item-qty-value")).to_have_text(str(qty))
        expect(item.get_by_test_id("cart-item-price")).to_have_text(won(45_000 * qty))

    # 5. 장바구니 API
    cart = member.api.cart()
    assert sorted((c["optionId"], c["quantity"]) for c in cart) == sorted(
        [(product.option("블랙", "260")["optionId"], 3), (product.option("블랙", "270")["optionId"], 1)]
    )
