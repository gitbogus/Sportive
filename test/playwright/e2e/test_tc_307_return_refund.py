"""TC-307 반품 신청 ~ 환불 (고도화 v1.2 CLM-001 ~ CLM-003, BR-030)

회원 화면에서 신청 → 관리자 화면(주문 관리 · 클레임 탭)에서 승인 → 회수 완료 → 회원 화면에서 결과 확인.
  - 배송 완료 주문 상세에 '교환/반품 신청'과 신청 마감 시각이 보이고, 신청하면 주문이 '교환·반품 접수'로 바뀌어 구매 확정 버튼이 사라진다.
  - 단순 변심 반품은 예상 환불 금액 = 결제 금액 − 반품 배송비 3,000원으로 보인다.
  - 회수 완료 후 주문은 REFUNDED, 재고는 원래대로, 환불 금액은 결제액 − 3,000원.
  - 내용 입력은 한 글자씩 입력해 모달 입력 결함(한 글자만 입력되던 문제)이 재발하지 않는지도 확인한다.
"""

from playwright.sync_api import Page, expect

from support import Api, Member, sign_in, won


def deliver(admin_api: Api, order_no: str) -> None:
    for status in ("PREPARING", "SHIPPING", "DELIVERED"):
        admin_api.call("PATCH", f"/admin/orders/{order_no}/status", data={"status": status})


def test_tc_307_반품_신청부터_환불까지(page: Page, member: Member, admin_api: Api, make_product, new_context, db) -> None:
    product = make_product(price=30_000, options=[("260", "블랙", 10)])
    option_id = product.option("블랙", "260")["optionId"]
    order = member.api.create_order(option_id, 2)  # 60,000원 → 무료 배송
    order_no = order["orderNo"]
    assert member.api.pay_order(order_no)["status"] == "SUCCESS"
    deliver(admin_api, order_no)
    total = order["totalAmount"]
    assert total == 60_000

    # 1. 회원: 주문 상세 → 교환/반품 신청
    sign_in(page, member.token)
    page.goto(f"/mypage/orders/{order_no}")
    box = page.get_by_test_id("order-detail-claim")
    expect(box.get_by_test_id("order-detail-claim-deadline")).not_to_be_empty()
    expect(page.get_by_test_id("order-detail-confirm-btn")).to_be_visible()
    box.get_by_test_id("order-detail-claim-btn").click()

    modal = page.get_by_test_id("claim-modal")
    modal.get_by_test_id("claim-type-RETURN").check()
    modal.get_by_test_id("claim-reason-select").select_option("CHANGE_OF_MIND")
    expect(modal.get_by_test_id("claim-expected-refund")).to_contain_text(won(total - 3_000))
    modal.get_by_test_id("claim-reason-select").select_option("DEFECT")  # 불량은 배송비 없음
    expect(modal.get_by_test_id("claim-expected-refund")).to_contain_text(won(total))
    modal.get_by_test_id("claim-reason-select").select_option("CHANGE_OF_MIND")
    content = modal.get_by_test_id("claim-content-input")
    content.press_sequentially("색상이 화면과 달라요")
    expect(content).to_have_value("색상이 화면과 달라요")
    with page.expect_response(lambda r: r.url.endswith(f"/orders/{order_no}/claims") and r.request.method == "POST") as info:
        modal.get_by_test_id("claim-submit-btn").click()
    assert info.value.status == 201
    claim = info.value.json()
    assert (claim["status"], claim["returnFee"], claim["orderStatus"]) == ("REQUESTED", 3_000, "CLAIM_REQUESTED")

    expect(modal).to_have_count(0)
    expect(box.get_by_test_id("claim-status")).to_have_text("반품 접수")
    expect(page.get_by_test_id("order-status-badge").first).to_have_text("교환·반품 접수")
    expect(page.get_by_test_id("order-detail-confirm-btn")).to_have_count(0)  # 신청 중에는 구매 확정 불가

    # 2. 관리자: 주문 관리 → 클레임 탭 → 승인
    admin_page = new_context().new_page()
    sign_in(admin_page, admin_api.token)
    admin_page.goto("/admin/orders")
    admin_page.get_by_test_id("admin-orders-tab-claims").click()
    row = admin_page.locator(f'[data-testid="admin-claim-row"][data-order-no="{order_no}"]')
    expect(row).to_contain_text("반품")
    row.click()
    drawer = admin_page.get_by_test_id("admin-claim-drawer")
    expect(drawer.get_by_test_id("admin-claim-refund")).to_contain_text(won(total - 3_000))
    with admin_page.expect_response(lambda r: f"/admin/claims/{claim['claimId']}" in r.url) as info:
        drawer.get_by_test_id("admin-claim-approve-btn").click()
    assert info.value.json()["orderStatus"] == "RETURNING"

    # 3. 관리자: 회수 중 → 회수 완료 (확인 창 수락)
    admin_page.get_by_test_id("admin-claim-filter-APPROVED").click()
    row.click()
    admin_page.once("dialog", lambda d: d.accept())
    with admin_page.expect_response(lambda r: f"/admin/claims/{claim['claimId']}" in r.url) as info:
        drawer.get_by_test_id("admin-claim-complete-btn").click()
    done = info.value.json()
    assert (done["status"], done["orderStatus"], done["refundAmount"]) == ("COMPLETED", "REFUNDED", total - 3_000)
    expect(admin_page.get_by_test_id("toast").last).to_contain_text(f"반품을 완료했습니다. 환불 금액 {won(total - 3_000)}")

    # 4. 회원: 결과 확인 (주문 상태 · 환불 금액 · 알림 배지)
    page.reload()
    expect(page.get_by_test_id("order-status-badge").first).to_have_text("환불 완료")
    expect(box.get_by_test_id("claim-status")).to_have_text("반품 완료")
    expect(box.get_by_test_id("order-detail-claim-refund")).to_have_text(won(total - 3_000))
    expect(page.get_by_test_id("header-noti-count")).to_have_text("2")  # 승인 · 완료 알림

    if db is not None:
        assert db.row("SELECT stock FROM product_option WHERE option_id = %s", option_id)["stock"] == 10
        p = db.row("SELECT p.status FROM payment p JOIN orders o ON o.order_id = p.order_id WHERE o.order_no = %s AND p.status <> 'FAILED'",
                   order_no)
        assert p["status"] == "CANCELLED"
        c = db.row("SELECT status, return_fee, refund_amount, processed_by FROM order_claim WHERE claim_id = %s", claim["claimId"])
        assert (c["status"], c["return_fee"], c["refund_amount"], c["processed_by"]) == ("COMPLETED", 3_000, total - 3_000, "admin")
        hist = db.rows("""SELECT h.from_status, h.to_status FROM order_status_history h JOIN orders o ON o.order_id = h.order_id
                          WHERE o.order_no = %s ORDER BY h.history_id""", order_no)
        assert [(h["from_status"], h["to_status"]) for h in hist][-3:] == [
            ("DELIVERED", "CLAIM_REQUESTED"), ("CLAIM_REQUESTED", "RETURNING"), ("RETURNING", "REFUNDED")]
