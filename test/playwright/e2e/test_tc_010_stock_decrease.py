"""TC-010 재고 차감 확인 → 100 → 주문 수량만큼 감소

재고 100개인 옵션을 3개 주문·결제하면 (재고는 결제 성공 시점에 차감된다)
  - 주문한 옵션만 100 → 97, 다른 옵션은 100 그대로 (상품 API·DB)
  - 재고 이력에 '차감(주문) -3 → 97' 이 주문번호와 함께 남는다.
  - 관리자 재고 관리 화면과 상품 상세 화면에도 97 이 보인다.
"""

from playwright.sync_api import Page, expect

from support import Api, Db, Member, Receiver, pay, sign_in

STOCK = 100
QTY = 3


def test_tc_010_재고_차감_확인(page: Page, new_context, member: Member, admin_api: Api, db: Db | None, make_product) -> None:
    product = make_product(price=21_000, options=[("260", "블랙", STOCK), ("270", "블랙", STOCK)])
    ordered, other = product.option("블랙", "260"), product.option("블랙", "270")
    member.api.add_to_cart(ordered["optionId"], QTY)

    # 주문서를 만들기만 해서는 재고가 줄지 않는다 — 결제 전 재고 확인
    sign_in(page, member.token)
    page.goto("/cart")
    page.get_by_role("button", name="1개 상품 주문하기").click()
    expect(page.get_by_role("heading", name="주문서 작성", level=1)).to_be_visible()
    assert admin_api.product(product.product_id)["options"] == product.options

    # 1. 3개 결제
    order, _ = pay(page, Receiver(), "1111")
    order_no = order["orderNo"]
    expect(page.get_by_test_id("order-complete-order-no")).to_have_text(order_no)

    # 2. 상품 API — 주문한 옵션만 97
    stocks = {o["optionId"]: o["stock"] for o in admin_api.product(product.product_id)["options"]}
    assert stocks == {ordered["optionId"]: STOCK - QTY, other["optionId"]: STOCK}

    # 재고 이력: 신규 등록 입고 +100, 결제 차감 -3
    history = admin_api.inventory_history(ordered["optionId"])
    assert [(h["type"], h["changeQty"], h["afterQty"], h.get("orderNo")) for h in history] == [
        ("ORDER", -QTY, STOCK - QTY, order_no),
        ("IN", STOCK, STOCK, None),
    ]
    assert history[0]["createdBy"] == member.login_id
    assert admin_api.inventory_history(other["optionId"])[0]["type"] == "IN"

    if db is not None:
        rows = db.rows("SELECT option_id, stock FROM product_option WHERE product_id = %s", product.product_id)
        assert {r["option_id"]: r["stock"] for r in rows} == stocks

    # 3. 회원 화면 — 상품 상세에 남은 재고 97
    page.goto(f"/products/{product.product_id}")
    detail = page.get_by_test_id("product-detail")
    detail.get_by_role("group", name="사이즈 선택").get_by_role("button", name="260").click()
    expect(detail.get_by_test_id("product-detail-stock")).to_have_text(f"재고 {STOCK - QTY}개")

    # 4. 관리자 화면 — 재고 관리에서 97, 이력에 '차감(주문)' (관리자는 별도 브라우저 컨텍스트로 연다)
    # new_context 는 pytest-playwright 가 같은 설정(base_url·locale)으로 만들고 끝나면 닫는다
    admin_page = new_context().new_page()
    sign_in(admin_page, admin_api.token)
    admin_page.goto("/admin/inventory")
    admin_page.get_by_label("상품 검색").fill(product.code)
    admin_page.get_by_role("button", name="검색", exact=True).click()
    rows = admin_page.get_by_test_id("admin-inventory-row")
    expect(rows).to_have_count(2)
    row = rows.filter(has_text="블랙 / 260")
    expect(row.get_by_test_id("admin-inventory-stock")).to_have_text(str(STOCK - QTY))
    expect(rows.filter(has_text="블랙 / 270").get_by_test_id("admin-inventory-stock")).to_have_text(str(STOCK))

    row.click()
    lines = admin_page.get_by_test_id("admin-inventory-history").get_by_role("row").filter(has=admin_page.get_by_role("cell"))
    expect(lines).to_have_count(2)
    latest = lines.first.get_by_role("cell")
    expect(latest.nth(1)).to_contain_text("차감(주문)")
    expect(latest.nth(1)).to_contain_text(order_no)
    expect(latest.nth(2)).to_have_text(f"-{QTY}")
    expect(latest.nth(3)).to_have_text(str(STOCK - QTY))
