"""TC-312 관리자 작업 로그 (고도화 v1.2 ADM-009 · ADM-010, BR-032)

  - 관리자가 재고 관리 화면에서 재고를 바꾸면 작업 로그에 작업자 · 대상 · 변경 전 → 후가 남는다.
  - 대상 유형 · 대상 ID 필터로 찾을 수 있고, 로그를 고치거나 지우는 기능(화면 · API)은 없다.
  - 실패한 작업(재고 음수)은 기록되지 않는다.
"""

from playwright.sync_api import Page, expect

from support import ADMIN_ID, Api, sign_in


def test_tc_312_관리자_작업_로그(page: Page, admin_api: Api, make_product, db) -> None:
    product = make_product(price=25_000, options=[("260", "블랙", 7)])
    option_id = product.option("블랙", "260")["optionId"]
    sign_in(page, admin_api.token)

    # 1. 재고 관리 화면에서 7 → 12 로 변경
    page.goto("/admin/inventory")
    page.get_by_label("상품 검색").fill(product.code)
    page.get_by_label("상품 검색").press("Enter")
    row = page.locator(f'[data-testid="admin-inventory-row"][data-option-id="{option_id}"]')
    row.click()
    drawer = page.get_by_test_id("admin-inventory-drawer")
    drawer.get_by_test_id("admin-inventory-qty-input").fill("12")
    drawer.get_by_test_id("admin-inventory-reason-input").press_sequentially("E2E 입고 확인")
    with page.expect_response(lambda r: r.url.endswith(f"/admin/inventory/{option_id}") and r.request.method == "PATCH") as info:
        drawer.get_by_test_id("admin-inventory-save-btn").click()
    assert info.value.status == 204
    expect(row.get_by_test_id("admin-inventory-stock")).to_contain_text("12")

    # 실패한 작업은 남지 않는다
    try:
        admin_api.adjust_stock(option_id, -1, "음수")
    except AssertionError:
        pass

    # 2. 작업 로그: 대상 유형 · 대상 ID 로 찾기
    page.get_by_role("navigation", name="관리자 메뉴").get_by_role("link", name="작업 로그").click()
    page.get_by_test_id("admin-audit-target-select").select_option("STOCK")
    page.get_by_test_id("admin-audit-target-id-input").fill(str(option_id))
    page.get_by_test_id("admin-audit-search-btn").click()
    rows = page.get_by_test_id("admin-audit-row")
    expect(rows).to_have_count(1)
    log = rows.first
    expect(log).to_have_attribute("data-action", "STOCK_ADJUST")
    expect(log).to_contain_text(ADMIN_ID)
    expect(log).to_contain_text("재고 변경")
    expect(log).to_contain_text("E2E 입고 확인")
    diff = log.get_by_test_id("admin-audit-diff")
    expect(diff).to_contain_text("stock")
    expect(diff.locator(".before")).to_have_text("7")
    expect(diff).to_contain_text("→ 12")

    # 3. 수정 · 삭제 기능이 없다 (화면에 버튼 없음, API 도 없음)
    expect(log.get_by_role("button")).to_have_count(0)
    logs = admin_api.call("GET", "/admin/audit-logs", params={"targetType": "STOCK", "targetId": str(option_id)})["content"]
    assert len(logs) == 1
    log_id = logs[0]["logId"]
    for method in ("DELETE", "PATCH", "PUT"):
        res = admin_api.request.fetch(f"{admin_api.root}/admin/audit-logs/{log_id}", method=method,
                                      headers={"Authorization": f"Bearer {admin_api.token}"})
        assert res.status in (404, 405), f"{method} → {res.status}"

    if db is not None:
        r = db.row("SELECT admin_login_id, before_json, after_json FROM admin_audit_log WHERE log_id = %s", log_id)
        assert r["admin_login_id"] == ADMIN_ID
        assert r["before_json"] == {"stock": 7} and r["after_json"] == {"stock": 12}
