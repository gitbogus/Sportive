"""TC-008 가상 결제 성공 (1111) → 주문 완료 화면, 주문번호 표시

장바구니 상품으로 주문서를 작성하고 테스트 카드 1111 로 결제하면
  - 주문 생성 API 201 → 결제 API 200 (결제 상태 SUCCESS)
  - 주문 완료 화면(/orders/{주문번호}/complete)으로 이동하고 주문번호(ORD-YYYYMMDD-NNNNNN)·결제 금액이 보인다.
  - 결제한 상품은 장바구니에서 빠진다 (배지 0).
"""

import re

from playwright.sync_api import Page, expect

from support import ORDER_NO, Member, Receiver, pay, sign_in, won


def test_tc_008_가상_결제_성공(page: Page, member: Member, make_product) -> None:
    product = make_product(price=39_000, options=[("260", "블랙", 100)])
    member.api.add_to_cart(product.option("블랙", "260")["optionId"], 2)
    total = 39_000 * 2  # 78,000원 — 무료배송
    sign_in(page, member.token)

    # 1. 장바구니 → 주문서
    page.goto("/cart")
    expect(page.get_by_test_id("header-cart-count")).to_have_text("1")
    page.get_by_role("button", name="1개 상품 주문하기").click()
    expect(page.get_by_role("heading", name="주문서 작성", level=1)).to_be_visible()
    page.get_by_test_id("checkout-coupon-select").select_option("")  # 자동 추천된 가입 쿠폰 해제
    expect(page.get_by_test_id("checkout-total-amount")).to_have_text(won(total))

    # 테스트 카드 안내가 보인다
    expect(page.get_by_test_id("checkout-test-card-guide")).to_contain_text("1111 결제 성공")

    # 2. 배송지·카드번호 1111 입력 후 결제
    order, payment = pay(page, Receiver(), "1111")
    assert order["status"] == "ORDERED"
    assert ORDER_NO.match(order["orderNo"]), f"주문번호 형식이 아님: {order['orderNo']}"
    assert payment["status"] == "SUCCESS"
    assert payment["orderNo"] == order["orderNo"]
    assert payment["amount"] == total

    # 3. 주문 완료 화면 — 주문번호·결제 금액 표시
    expect(page).to_have_url(re.compile(rf"/orders/{order['orderNo']}/complete$"))
    complete = page.get_by_test_id("order-complete")
    expect(complete.get_by_role("heading", name="주문이 완료되었습니다", level=1)).to_be_visible()
    expect(complete.get_by_test_id("order-complete-order-no")).to_have_text(order["orderNo"])
    expect(complete.get_by_test_id("order-complete-amount")).to_have_text(won(total))
    expect(complete).to_contain_text(Receiver().name)
    expect(complete.get_by_role("link", name="주문 상세 보기")).to_have_attribute("href", f"/mypage/orders/{order['orderNo']}")

    # 장바구니에서 결제한 상품이 빠졌다
    expect(page.get_by_test_id("header-cart-count")).to_have_text("0")
