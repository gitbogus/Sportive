"""TC-302 재입고 알림 (고도화 v1.2 RST-001 ~ RST-004)

  - 품절 옵션을 고르면 '재입고 알림 신청' 버튼이 보이고, 신청하면 '알림 신청됨'으로 바뀐다.
  - 관리자 재고 관리에 '알림 대기 1명'이 보인다.
  - 관리자가 재고를 0 → 5 로 바꾸면 회원 헤더 알림 배지가 1 이 되고, 알림을 누르면 상품 상세로 가며 읽음 처리된다.
  - 신청은 NOTIFIED 로 바뀐다 (다시 입고돼도 알림은 한 번만).
"""

import re

from playwright.sync_api import Page, expect

from support import Api, Member, sign_in


def test_tc_302_재입고_알림(page: Page, member: Member, admin_api: Api, make_product, new_context, db) -> None:
    product = make_product(price=64_000, options=[("260", "블랙", 0), ("270", "블랙", 30)])
    sold_out = product.option("블랙", "260")
    sign_in(page, member.token)

    # 1. 품절 옵션 선택 → 재입고 알림 신청
    page.goto(f"/products/{product.product_id}")
    detail = page.get_by_test_id("product-detail")
    detail.get_by_role("group", name="사이즈 선택").get_by_role("button", name="260").click()
    expect(detail.get_by_test_id("product-detail-stock")).to_have_text("품절")
    box = detail.get_by_test_id("product-detail-restock")
    expect(box).to_contain_text("블랙 / 260")
    with page.expect_response(lambda r: r.url.endswith("/restock-requests") and r.request.method == "POST") as info:
        box.get_by_test_id("product-detail-restock-btn").click()
    assert info.value.status == 201
    expect(box.get_by_test_id("product-detail-restock-cancel-btn")).to_be_visible()
    assert [r["optionId"] for r in member.api.restock_requests(product.product_id)] == [sold_out["optionId"]]

    # 재고 있는 옵션에는 신청 버튼이 없다
    detail.get_by_role("group", name="사이즈 선택").get_by_role("button", name="270").click()
    expect(detail.get_by_test_id("product-detail-restock")).to_have_count(0)

    # 2. 관리자 재고 관리: 알림 대기 1명
    admin_page = new_context().new_page()
    sign_in(admin_page, admin_api.token)
    admin_page.goto("/admin/inventory")
    admin_page.get_by_label("상품 검색").fill(product.code)
    admin_page.get_by_label("상품 검색").press("Enter")
    row = admin_page.locator(f'[data-testid="admin-inventory-row"][data-option-id="{sold_out['optionId']}"]')
    expect(row.get_by_test_id("admin-inventory-restock-waiting")).to_have_text("1명")

    # 3. 입고 (0 → 5) → 회원 알림 배지 1
    admin_api.adjust_stock(sold_out["optionId"], 5, "E2E 재입고")
    page.goto("/")
    badge = page.get_by_test_id("header-noti-count")
    expect(badge).to_have_text("1")

    # 4. 알림 열기 → 클릭 → 상품 상세, 배지 사라짐
    page.get_by_test_id("header-noti-btn").click()
    item = page.get_by_test_id("noti-item")
    expect(item).to_have_count(1)
    expect(item).to_contain_text(f"{product.name} (블랙 / 260) 상품이 다시 입고되었어요.")
    item.click()
    expect(page).to_have_url(re.compile(rf"/products/{product.product_id}$"))
    expect(badge).to_have_count(0)
    assert member.api.unread_notifications() == 0
    assert member.api.restock_requests(product.product_id) == []

    # 5. 다시 품절 → 입고돼도 알림은 늘지 않는다
    admin_api.adjust_stock(sold_out["optionId"], 0, "E2E 품절")
    admin_api.adjust_stock(sold_out["optionId"], 3, "E2E 재입고 2")
    assert member.api.unread_notifications() == 0

    if db is not None:
        r = db.row("SELECT status, notified_at FROM restock_request WHERE member_id = %s AND option_id = %s",
                   member.member_id, sold_out["optionId"])
        assert r["status"] == "NOTIFIED" and r["notified_at"] is not None
        n = db.row("SELECT type, link_url, read_at FROM notification WHERE member_id = %s", member.member_id)
        assert (n["type"], n["link_url"]) == ("RESTOCK", f"/products/{product.product_id}") and n["read_at"] is not None
