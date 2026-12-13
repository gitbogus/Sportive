"""TC-009 주문 데이터 생성 확인 → API/DB로 주문·상세·결제 확인

화면에서 '바로 구매'로 결제를 마친 뒤, 화면 밖에서 데이터가 맞게 만들어졌는지 확인한다.
  - API: 내 주문 목록·주문 상세(주문·주문 상품·결제·상태 이력), 관리자 주문 목록
  - DB:  orders · order_item · payment · order_status_history
"""

import re

from playwright.sync_api import Page, expect

from support import Api, Db, Member, Receiver, pay, sign_in

PRICE = 32_000
QTY = 1  # 32,000원 → 배송비 3,000원
SHIPPING = 3_000


def test_tc_009_주문_데이터_생성_확인(page: Page, member: Member, admin_api: Api, db: Db | None, make_product) -> None:
    product = make_product(price=PRICE, options=[("260", "블랙", 100), ("270", "블랙", 100)])
    option = product.option("블랙", "270")
    receiver = Receiver(name="이주문", phone="010-3456-7890", zipcode="04524", address1="서울특별시 중구 세종대로 110", address2="3층")
    sign_in(page, member.token)

    # 1. 상품 상세 → 바로 구매 → 결제 (1111)
    page.goto(f"/products/{product.product_id}")
    detail = page.get_by_test_id("product-detail")
    detail.get_by_role("group", name="색상 선택").get_by_role("button", name="블랙").click()
    detail.get_by_role("group", name="사이즈 선택").get_by_role("button", name="270").click()
    detail.get_by_role("button", name="바로 구매").click()
    expect(page.get_by_role("heading", name="주문서 작성", level=1)).to_be_visible()
    page.get_by_test_id("checkout-coupon-select").select_option("")  # 자동 추천된 가입 쿠폰 해제
    order, payment = pay(page, receiver, "1111")
    order_no = order["orderNo"]
    expect(page).to_have_url(re.compile(rf"/orders/{order_no}/complete$"))
    expect(page.get_by_test_id("order-complete-order-no")).to_have_text(order_no)

    total = PRICE * QTY + SHIPPING

    # 2. API — 주문 상세 (회원 본인)
    data = member.api.order(order_no)
    o, p = data["order"], data["payment"]
    assert o["orderNo"] == order_no
    assert o["memberId"] == member.member_id and o["memberLoginId"] == member.login_id
    assert o["status"] == "PAID"
    assert (o["itemsAmount"], o["shippingFee"], o["totalAmount"]) == (PRICE * QTY, SHIPPING, total)
    assert (o["receiverName"], o["receiverPhone"], o["shippingAddress"]) == (receiver.name, receiver.phone, receiver.shipping_address)
    assert len(o["items"]) == 1
    item = o["items"][0]
    assert {k: item[k] for k in ("productId", "optionId", "productName", "optionName", "unitPrice", "quantity", "lineAmount", "reviewed")} == {
        "productId": product.product_id, "optionId": option["optionId"], "productName": product.name, "optionName": "블랙 / 270",
        "unitPrice": PRICE, "quantity": QTY, "lineAmount": PRICE * QTY, "reviewed": False,
    }
    # 주문 생성은 회원, 결제 완료 전환은 결제 처리(SYSTEM)가 남긴다
    assert [(h["fromStatus"], h["toStatus"], h["changedBy"]) for h in o["history"]] == [
        (None, "ORDERED", member.login_id), ("ORDERED", "PAID", "SYSTEM")]
    assert p["paymentId"] == payment["paymentId"]
    assert (p["status"], p["amount"], p["cardLast4"]) == ("SUCCESS", total, "1111")

    # 내 주문 목록 맨 위에 있다 / 관리자 주문 목록에서 주문번호로 찾을 수 있다
    assert member.api.orders()[0]["orderNo"] == order_no
    admin_rows = admin_api.admin_orders(order_no)["content"]
    assert [(r["orderNo"], r["status"], r["memberLoginId"]) for r in admin_rows] == [(order_no, "PAID", member.login_id)]

    # 3. DB
    if db is None:
        return
    row = db.row(
        "SELECT order_id, member_id, status, items_amount, shipping_fee, total_amount, receiver_name, receiver_phone, shipping_address, from_cart"
        " FROM orders WHERE order_no = %s", order_no)
    order_id = row.pop("order_id")
    assert row == {
        "member_id": member.member_id, "status": "PAID", "items_amount": PRICE * QTY, "shipping_fee": SHIPPING, "total_amount": total,
        "receiver_name": receiver.name, "receiver_phone": receiver.phone, "shipping_address": receiver.shipping_address,
        "from_cart": False,  # 바로 구매
    }
    items = db.rows("SELECT product_id, option_id, product_name, option_name, unit_price, quantity FROM order_item WHERE order_id = %s", order_id)
    assert items == [{"product_id": product.product_id, "option_id": option["optionId"], "product_name": product.name,
                      "option_name": "블랙 / 270", "unit_price": PRICE, "quantity": QTY}]
    payments = db.rows("SELECT payment_id, amount, card_last4, status FROM payment WHERE order_id = %s", order_id)
    assert payments == [{"payment_id": payment["paymentId"], "amount": total, "card_last4": "1111", "status": "SUCCESS"}]
    history = db.rows("SELECT from_status, to_status, changed_by FROM order_status_history WHERE order_id = %s ORDER BY history_id", order_id)
    assert history == [
        {"from_status": None, "to_status": "ORDERED", "changed_by": member.login_id},
        {"from_status": "ORDERED", "to_status": "PAID", "changed_by": "SYSTEM"},
    ]
