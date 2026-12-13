"""TC-007 주문서 작성 → 금액·배송비 정확

장바구니에 담은 상품으로 주문서를 열면 상품 금액·배송비·최종 결제 금액이 업무 규칙대로 계산된다.
  - 배송비: 상품 금액 50,000원 이상 무료, 미만 3,000원 — 경계값(49,000 / 50,000) 양쪽을 확인한다.
  - 화면 금액 = 주문서 미리보기 API 금액 = 장바구니 화면 금액
"""

import pytest
from playwright.sync_api import Page, expect

from support import Member, shipping_fee, sign_in, won


@pytest.mark.parametrize(
    "lines, items_amount, fee",
    [
        pytest.param([("260", 1), ("270", 1)], 49_000, 3_000, id="49000원-배송비3000원"),
        pytest.param([("260", 2)], 50_000, 0, id="50000원-무료배송"),
    ],
)
def test_tc_007_주문서_금액_배송비(page: Page, member: Member, make_product, suffix: str, lines, items_amount, fee) -> None:
    # 옵션 가격은 상품 가격과 같으므로, 경계값 49,000원을 만들려고 가격이 다른 상품 두 개를 쓴다
    shoes = make_product(price=25_000, options=[("260", "블랙", 100)])
    socks = make_product(price=24_000, options=[("270", "블랙", 100)], name=f"E2E 러닝 양말 {suffix}")
    by_size = {"260": shoes, "270": socks}
    for size, qty in lines:
        product = by_size[size]
        member.api.add_to_cart(product.option("블랙", size)["optionId"], qty)
    assert sum(by_size[s].price * q for s, q in lines) == items_amount and shipping_fee(items_amount) == fee
    total = items_amount + fee
    sign_in(page, member.token)

    # 1. 장바구니 화면 금액
    page.goto("/cart")
    expect(page.get_by_test_id("cart-item")).to_have_count(len(lines))
    expect(page.get_by_test_id("cart-items-amount")).to_have_text(won(items_amount))
    expect(page.get_by_test_id("cart-shipping-fee")).to_have_text(won(fee) if fee else "무료")
    expect(page.get_by_test_id("cart-total-amount")).to_have_text(won(total))

    # 2. 주문하기 → 주문서. 금액은 서버(주문서 미리보기 API)가 계산한다
    with page.expect_response(lambda r: r.url.endswith("/api/v1/orders/preview")) as info:
        page.get_by_role("button", name=f"{len(lines)}개 상품 주문하기").click()
    preview = info.value.json()
    assert info.value.status == 200
    assert (preview["itemsAmount"], preview["shippingFee"], preview["totalAmount"]) == (items_amount, fee, total)

    expect(page.get_by_role("heading", name="주문서 작성", level=1)).to_be_visible()
    # 가입 쿠폰이 자동 추천(UX-004)되므로 '쿠폰 사용 안 함'으로 바꿔 쿠폰 없는 금액을 확인한다
    page.get_by_test_id("checkout-coupon-select").select_option("")
    checkout_items = page.get_by_test_id("checkout-item")
    expect(checkout_items).to_have_count(len(lines))
    for size, qty in lines:
        product = by_size[size]
        row = checkout_items.filter(has_text=product.name)
        expect(row).to_contain_text(f"블랙 / {size} · {qty}개")
        expect(row).to_contain_text(won(product.price * qty))

    # 3. 결제 정보: 상품 금액·배송비·최종 결제 금액
    summary = page.get_by_role("complementary", name="결제 정보")
    expect(summary.get_by_test_id("checkout-items-amount")).to_have_text(won(items_amount))
    expect(summary.get_by_test_id("checkout-shipping-fee")).to_have_text(won(fee) if fee else "무료")
    expect(summary.get_by_test_id("checkout-total-amount")).to_have_text(won(total))
    expect(summary.get_by_role("button", name=f"{won(total)} 결제하기")).to_be_enabled()

    # 주문자 정보는 회원 정보로 채워져 있다
    orderer = page.get_by_role("region", name="주문자")
    expect(orderer.get_by_label("이름")).to_have_value(member.name)
    expect(orderer.get_by_label("연락처")).to_have_value(member.phone)
