"""TC-003 상품 옵션 및 재고 등록 → 옵션 2개, 재고 각 100개

옵션(사이즈 × 색상)은 상품 등록 창에서 함께 등록한다. 옵션 2개를 재고 100개씩 등록하면
  - 재고 관리 화면에 옵션 2줄이 재고 100, '정상' 으로 보이고, 재고 이력에 '입고 +100 → 100' 이 남는다.
  - 상품 상세 API 의 옵션·재고가 같다.
"""

from playwright.sync_api import Page, expect

from support import Api, Db, fill_product_form, open_product_form, product_input, sign_in

OPTIONS = [("260", "블랙", 100), ("270", "블랙", 100)]


def test_tc_003_상품_옵션_및_재고_등록(page: Page, admin_api: Api, db: Db | None, suffix: str, created_products: list[int]) -> None:
    body = product_input(suffix, options=OPTIONS)
    sign_in(page, admin_api.token)

    # 1. 상품 등록 창에서 '+ 옵션 추가' 로 옵션 2개를 만들고 재고 100씩 입력해 등록
    dialog = open_product_form(page)
    fill_product_form(dialog, body)
    with page.expect_response(lambda r: r.url.endswith("/api/v1/admin/products") and r.request.method == "POST") as info:
        dialog.get_by_role("button", name="등록", exact=True).click()
    assert info.value.status == 201, f"상품 등록 API 응답 {info.value.status}: {info.value.text()}"
    product_id = info.value.json()["productId"]
    created_products.append(product_id)
    expect(dialog).to_be_hidden()

    # 상품 목록: 옵션 2개 / 총재고 200
    page.get_by_label("상품명·상품 코드 검색").fill(body["productCode"])
    page.get_by_test_id("admin-product-search-btn").click()
    expect(page.get_by_test_id("admin-product-row")).to_have_count(1)
    expect(page.get_by_test_id("admin-product-row").get_by_role("cell").nth(4)).to_have_text("2 / 200")

    # 2. 재고 관리 화면 — 옵션별 재고 100
    page.get_by_role("navigation", name="관리자 메뉴").get_by_role("link", name="재고 관리").click()
    expect(page.get_by_role("heading", name="재고 관리", level=1)).to_be_visible()
    page.get_by_label("상품 검색").fill(body["productCode"])
    page.get_by_role("button", name="검색", exact=True).click()

    rows = page.get_by_test_id("admin-inventory-row")
    expect(rows).to_have_count(2)
    for size, color, stock in OPTIONS:
        row = rows.filter(has_text=f"{color} / {size}")
        expect(row).to_have_count(1)
        expect(row).to_contain_text(body["name"])
        expect(row.get_by_test_id("admin-inventory-stock")).to_have_text(str(stock))
        expect(row.get_by_role("cell").nth(3)).to_have_text("정상")

    # 옵션을 고르면 재고 이력에 신규 등록 입고가 한 줄 있다
    rows.filter(has_text="블랙 / 260").click()
    drawer = page.get_by_test_id("admin-inventory-drawer")
    expect(drawer).to_contain_text("블랙 / 260 · 현재 100개")
    # 머리글 줄(columnheader)을 빼고 데이터 줄(cell)만
    history = drawer.get_by_test_id("admin-inventory-history").get_by_role("row").filter(has=page.get_by_role("cell"))
    expect(history).to_have_count(1)
    expect(history.get_by_role("cell").nth(1)).to_contain_text("입고")
    expect(history.get_by_role("cell").nth(2)).to_have_text("+100")
    expect(history.get_by_role("cell").nth(3)).to_have_text("100")

    # 3. 상품 상세 API — 옵션 2개, 재고 각 100
    options = admin_api.product(product_id)["options"]
    assert sorted((o["size"], o["color"], o["stock"]) for o in options) == OPTIONS

    if db is not None:
        stocks = db.rows("SELECT size, color, stock FROM product_option WHERE product_id = %s ORDER BY size", product_id)
        assert [(r["size"], r["color"], r["stock"]) for r in stocks] == OPTIONS
