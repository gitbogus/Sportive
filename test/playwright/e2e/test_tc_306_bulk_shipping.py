"""TC-306 배송 상태 일괄 변경 (고도화 v1.2 UX-101)

회원 주문 3건(결제 완료 2건, 미결제 1건)을 관리자 주문 관리에서 모두 선택해 '배송 준비'로 일괄 변경하면
  - 결과 요약: 성공 2건, 실패 1건과 사유(미결제 주문은 바꿀 수 없음)
  - 실패한 1건만 선택이 남고, 결제한 2건은 '배송 준비' + 운송장 번호가 생긴다.
"""

from playwright.sync_api import Page, expect

from support import Api, Member, sign_in


def test_tc_306_배송_상태_일괄_변경(page: Page, member: Member, admin_api: Api, make_product) -> None:
    product = make_product(price=30_000)
    option_id = product.option("블랙", "260")["optionId"]
    paid = []
    for _ in range(2):
        no = member.api.create_order(option_id)["orderNo"]
        assert member.api.pay_order(no)["status"] == "SUCCESS"
        paid.append(no)
    unpaid = member.api.create_order(option_id)["orderNo"]

    sign_in(page, admin_api.token)
    page.goto("/admin/orders")
    page.get_by_test_id("admin-order-search-input").fill(member.login_id)
    page.get_by_test_id("admin-order-search-btn").click()
    rows = page.get_by_test_id("admin-order-row")
    expect(rows).to_have_count(3)

    # 1. 전체 선택 → 배송 준비로 일괄 변경
    page.get_by_test_id("admin-order-check-all").check()
    expect(page.get_by_test_id("admin-bulk-count")).to_have_text("3건 선택")
    page.get_by_test_id("admin-bulk-status-select").select_option("PREPARING")
    with page.expect_response(lambda r: r.url.endswith("/admin/orders/status") and r.request.method == "PATCH") as info:
        page.get_by_test_id("admin-bulk-apply-btn").click()
    result = info.value.json()
    assert sorted(result["succeeded"]) == sorted(paid)
    assert [(f["orderNo"], f["code"]) for f in result["failed"]] == [(unpaid, "INVALID_ORDER_STATUS")]

    # 2. 결과 요약과 남은 선택
    summary = page.get_by_test_id("admin-bulk-result")
    expect(summary.get_by_test_id("admin-bulk-success-count")).to_have_text("2")
    expect(summary.get_by_test_id("admin-bulk-fail-count")).to_have_text("1")
    expect(summary.get_by_test_id("admin-bulk-fail-item")).to_contain_text(unpaid)
    expect(page.get_by_test_id("admin-bulk-count")).to_have_text("1건 선택")
    expect(rows.filter(has_text=unpaid).get_by_test_id("admin-order-check")).to_be_checked()

    # 3. 목록 상태와 API
    for no in paid:
        expect(rows.filter(has_text=no)).to_contain_text("배송 준비")
        o = member.api.order(no)["order"]
        assert o["status"] == "PREPARING" and o["trackingNo"]
    assert member.api.order(unpaid)["order"]["status"] == "ORDERED"
