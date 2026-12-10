"""TC-002 상품 신규 등록 → 목록에 노출, DB 저장

관리자가 상품 관리 화면에서 상품을 등록하면
  - 등록 API 가 201 이고, 상품 관리 목록에서 검색된다.
  - DB(product·product_option·inventory_history)와 상품 API 에 입력값 그대로 저장되어 있다.
"""

from playwright.sync_api import Page, expect

from support import ADMIN_ID, RUNNING_SHOES, Api, Db, fill_product_form, open_product_form, product_input, sign_in, won


def test_tc_002_상품_신규_등록(page: Page, admin_api: Api, db: Db | None, suffix: str, created_products: list[int]) -> None:
    body = product_input(suffix, price=89_000, options=[("265", "네이비", 30)])
    sign_in(page, admin_api.token)

    # 1. 상품 관리 → '상품 등록' 창에 상품 정보 입력
    dialog = open_product_form(page)
    fill_product_form(dialog, body)

    # 2. 등록 — API 응답 확인
    with page.expect_response(lambda r: r.url.endswith("/api/v1/admin/products") and r.request.method == "POST") as info:
        dialog.get_by_role("button", name="등록", exact=True).click()
    res = info.value
    assert res.status == 201, f"상품 등록 API 응답 {res.status}: {res.text()}"
    product_id = res.json()["productId"]
    created_products.append(product_id)

    expect(page.get_by_test_id("toast")).to_contain_text(f"상품이 등록되었습니다. ({body['productCode']})")
    expect(dialog).to_be_hidden()

    # 3. 목록에 노출 — 상품 코드로 검색하면 등록한 상품 한 줄이 나온다
    page.get_by_label("상품명·상품 코드 검색").fill(body["productCode"])
    page.get_by_test_id("admin-product-search-btn").click()
    rows = page.get_by_test_id("admin-product-row")
    expect(rows).to_have_count(1)
    row = rows.first
    expect(row).to_have_attribute("data-product-id", str(product_id))
    cells = row.get_by_role("cell")
    expect(cells.nth(0)).to_have_text(body["productCode"])
    expect(cells.nth(1)).to_contain_text(body["name"])
    expect(cells.nth(1)).to_contain_text(body["brand"])
    expect(cells.nth(2)).to_have_text("러닝화")
    expect(cells.nth(3)).to_have_text(won(89_000))
    expect(cells.nth(4)).to_have_text("1 / 30")  # 옵션 수 / 총재고
    expect(cells.nth(6)).to_have_text("판매 중")

    # 4. 저장 확인 — 상품 API
    detail = admin_api.product(product_id)
    assert {k: detail[k] for k in ("productCode", "name", "brand", "categoryId", "price", "status", "description")} == {
        "productCode": body["productCode"], "name": body["name"], "brand": "SPORTIVE", "categoryId": RUNNING_SHOES,
        "price": 89_000, "status": "ON_SALE", "description": body["description"],
    }
    assert [(o["size"], o["color"], o["stock"]) for o in detail["options"]] == [("265", "네이비", 30)]

    # 5. 저장 확인 — DB
    if db is None:
        return
    row = db.row("SELECT product_code, name, brand, category_id, price, status, description FROM product WHERE product_id = %s", product_id)
    assert row == {
        "product_code": body["productCode"], "name": body["name"], "brand": "SPORTIVE", "category_id": RUNNING_SHOES,
        "price": 89_000, "status": "ON_SALE", "description": body["description"],
    }
    option = db.row("SELECT option_id, size, color, stock FROM product_option WHERE product_id = %s", product_id)
    assert (option["size"], option["color"], option["stock"]) == ("265", "네이비", 30)
    history = db.row("SELECT type, change_qty, after_qty, created_by FROM inventory_history WHERE option_id = %s", option["option_id"])
    assert history == {"type": "IN", "change_qty": 30, "after_qty": 30, "created_by": ADMIN_ID}
