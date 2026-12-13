"""E2E 공통 도구 — API 호출, 테스트 데이터 만들기, DB 조회, 자주 쓰는 화면 조작.

기획서 6-4 "독립성": 각 테스트는 필요한 데이터를 API로 직접 만든다 (고유 접미어 사용).
그래서 TC-005 이후 테스트는 앞 TC 의 결과(등록한 상품·로그인 상태)에 기대지 않고
회원·상품·장바구니를 API 로 준비한 뒤 확인하려는 단계만 화면으로 진행한다.
"""

from __future__ import annotations

import json
import os
import re
import secrets
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path
from typing import Any
from zoneinfo import ZoneInfo

from playwright.sync_api import APIRequestContext, Page, expect

TOKEN_KEY = "sportive-access-token"  # frontend/src/api/client.ts
PASSWORD = os.environ.get("TEST_PASSWORD", "Test1234!")
ADMIN_ID = os.environ.get("ADMIN_LOGIN_ID", "admin")

FREE_SHIPPING_THRESHOLD = 50_000  # 업무 규칙: 5만 원 이상 무료배송
SHIPPING_FEE = 3_000

RUNNING_SHOES = 11  # 카테고리 '운동화 > 러닝화' (V1__init.sql)

ORDER_NO = re.compile(r"^ORD-\d{8}-\d{6}$")


def won(n: int) -> str:
    """화면 금액 표기 (frontend/src/utils/format.ts 의 won)."""
    return f"{n:,}원"


def shipping_fee(items_amount: int) -> int:
    return 0 if items_amount <= 0 or items_amount >= FREE_SHIPPING_THRESHOLD else SHIPPING_FEE


def unique_suffix() -> str:
    """테스트 데이터 고유 접미어. 예: 20261210ab12cd (서울 날짜 + 임의 6자)."""
    return datetime.now(ZoneInfo("Asia/Seoul")).strftime("%Y%m%d") + secrets.token_hex(3)


# ── API ───────────────────────────────────────────────────────────────


class ApiError(AssertionError):
    pass


class Api:
    """/api/v1 호출. 프론트엔드 개발 서버의 /api 프록시를 거쳐 화면과 같은 경로로 부른다."""

    def __init__(self, request: APIRequestContext, base_url: str, token: str | None = None) -> None:
        self.request = request
        self.root = base_url.rstrip("/") + "/api/v1"
        self.token = token

    def as_token(self, token: str) -> Api:
        return Api(self.request, self.root.removesuffix("/api/v1"), token)

    def call(self, method: str, path: str, *, data: Any = None, params: dict | None = None,
             headers: dict | None = None, expected: int = 200) -> Any:
        h = {"Authorization": f"Bearer {self.token}"} if self.token else {}
        h.update(headers or {})
        res = self.request.fetch(self.root + path, method=method, data=data, params=params, headers=h)
        if res.status != expected:
            raise ApiError(f"{method} {path} → {res.status} (기대 {expected}): {res.text()}")
        body = res.text()
        return json.loads(body) if body else None

    # 인증·회원
    def login(self, login_id: str, password: str = PASSWORD) -> dict:
        return self.call("POST", "/auth/login", data={"loginId": login_id, "password": password})

    def signup(self, login_id: str, name: str, email: str, phone: str, password: str = PASSWORD) -> dict:
        body = {"loginId": login_id, "password": password, "name": name, "email": email, "phone": phone}
        return self.call("POST", "/auth/signup", data=body, expected=201)

    # 상품
    def product(self, product_id: int) -> dict:
        return self.call("GET", f"/products/{product_id}")

    def products(self, **params: Any) -> dict:
        return self.call("GET", "/products", params=params)

    # 장바구니
    def cart(self) -> list[dict]:
        return self.call("GET", "/cart-items")

    def add_to_cart(self, option_id: int, quantity: int) -> None:
        self.call("POST", "/cart-items", data={"optionId": option_id, "quantity": quantity}, expected=201)

    # 주문
    def order(self, order_no: str) -> dict:
        return self.call("GET", f"/orders/{order_no}")

    def orders(self) -> list[dict]:
        return self.call("GET", "/orders")

    # 관리자
    def create_product(self, body: dict) -> dict:
        return self.call("POST", "/admin/products", data=body, expected=201)

    def set_product_status(self, product_id: int, status: str) -> None:
        self.call("PATCH", f"/admin/products/{product_id}", data={"status": status}, expected=204)

    def admin_products(self, q: str) -> dict:
        return self.call("GET", "/admin/products", params={"q": q})

    def admin_inventory(self, q: str) -> dict:
        return self.call("GET", "/admin/inventory", params={"q": q})

    def inventory_history(self, option_id: int) -> list[dict]:
        return self.call("GET", f"/admin/inventory/{option_id}/history")

    def admin_orders(self, keyword: str) -> dict:
        return self.call("GET", "/admin/orders", params={"keyword": keyword})

    # 고도화 v1.2 2차 — 찜 · 재입고 알림 · 알림함 · 주문 (API 로 준비 데이터를 만들 때)
    def wishlist_ids(self) -> list[int]:
        return self.call("GET", "/wishlist/ids")

    def restock_requests(self, product_id: int) -> list[dict]:
        return self.call("GET", "/restock-requests", params={"productId": product_id})

    def unread_notifications(self) -> int:
        return self.call("GET", "/notifications/unread-count")["unread"]

    def adjust_stock(self, option_id: int, quantity: int, reason: str = "E2E 재고 변경") -> None:
        self.call("PATCH", f"/admin/inventory/{option_id}", data={"quantity": quantity, "reason": reason}, expected=204)

    def create_order(self, option_id: int, quantity: int = 1) -> dict:
        body = {"lines": [{"optionId": option_id, "quantity": quantity}], "fromCart": False, "receiverName": "김배송",
                "receiverPhone": "010-2345-6789", "zipcode": "06236", "address1": "서울특별시 강남구 테헤란로 123", "address2": "5층"}
        return self.call("POST", "/orders", data=body, expected=201)

    def pay_order(self, order_no: str, card_number: str = "1111") -> dict:
        return self.call("POST", "/payments", data={"orderNo": order_no, "cardNumber": card_number},
                         headers={"Idempotency-Key": f"e2e-{order_no}-{unique_suffix()}"})


# ── 테스트 데이터 ─────────────────────────────────────────────────────


@dataclass
class Member:
    member_id: int
    login_id: str
    name: str
    phone: str
    token: str
    api: Api
    password: str = PASSWORD


@dataclass
class Product:
    product_id: int
    code: str
    name: str
    brand: str
    price: int
    options: list[dict] = field(default_factory=list)  # optionId·size·color·stock (상세 API 응답)

    def option(self, color: str, size: str) -> dict:
        return next(o for o in self.options if o["color"] == color and o["size"] == size)


def product_input(suffix: str, *, price: int = 59_000, options: list[tuple[str, str, int]] | None = None,
                  name: str | None = None, status: str = "ON_SALE") -> dict:
    """상품 등록 요청 본문. options 는 (사이즈, 색상, 재고) 목록."""
    options = options or [("260", "블랙", 100), ("270", "블랙", 100)]
    return {
        "name": name or f"E2E 러닝화 {suffix}",
        "productCode": f"E2E-{suffix}".upper(),
        "brand": "SPORTIVE",
        "categoryId": RUNNING_SHOES,
        "price": price,
        "description": f"자동화 테스트용 상품입니다. ({suffix})",
        "status": status,
        "options": [{"size": s, "color": c, "stock": n} for s, c, n in options],
    }


# ── DB (기획서 6-1 'DB 검증: SQL') ────────────────────────────────────


def _local_db_password() -> str | None:
    """DB_PASSWORD 가 없으면 백엔드 로컬 설정(application-local.yml, git 제외)의 값을 쓴다."""
    path = Path(__file__).resolve().parents[2] / "backend/src/main/resources/application-local.yml"
    if not path.exists():
        return None
    m = re.search(r"^\s*password:\s*(.+?)\s*$", path.read_text(encoding="utf-8"), re.M)
    return m.group(1).strip("'\"") if m else None


def connect_db():
    """PostgreSQL 연결. 비밀번호를 찾지 못하면 None (DB 확인을 건너뛴다)."""
    password = os.environ.get("DB_PASSWORD") or _local_db_password()
    if not password:
        return None
    import pg8000.dbapi

    conn = pg8000.dbapi.connect(
        host=os.environ.get("DB_HOST", "localhost"),
        port=int(os.environ.get("DB_PORT", "5432")),
        database=os.environ.get("DB_NAME", "sportive"),
        user=os.environ.get("DB_USERNAME", "postgres"),
        password=password,
    )
    conn.autocommit = True
    return conn


class Db:
    def __init__(self, conn) -> None:
        self.conn = conn

    def rows(self, sql: str, *params: Any) -> list[dict]:
        cur = self.conn.cursor()
        try:
            cur.execute(sql, params)
            cols = [c[0] for c in cur.description]
            return [dict(zip(cols, r)) for r in cur.fetchall()]
        finally:
            cur.close()

    def row(self, sql: str, *params: Any) -> dict:
        found = self.rows(sql, *params)
        assert len(found) == 1, f"DB 조회 결과가 1건이 아님 ({len(found)}건): {sql} {params}"
        return found[0]


# ── 화면 조작 ─────────────────────────────────────────────────────────


def sign_in(page: Page, token: str) -> None:
    """로그인 화면을 거치지 않고 토큰을 넣는다 (로그인 자체는 TC-001·TC-004 에서 확인)."""
    page.context.add_init_script(f"window.localStorage.setItem({json.dumps(TOKEN_KEY)}, {json.dumps(token)})")


def open_product_form(page: Page):
    """관리자 상품 관리 화면에서 '상품 등록' 창을 연다."""
    page.goto("/admin/products")
    expect(page.get_by_role("heading", name="상품 관리", level=1)).to_be_visible()
    page.get_by_test_id("admin-product-create-btn").click()
    dialog = page.get_by_role("dialog", name="상품 등록")
    expect(dialog).to_be_visible()
    return dialog


def fill_product_form(dialog, body: dict, category_label: str = "러닝화") -> None:
    """product_input() 본문대로 상품 등록 창을 채운다. 옵션 줄이 모자라면 '+ 옵션 추가'로 늘린다."""
    dialog.get_by_label("상품명 *").fill(body["name"])
    dialog.get_by_label("상품 코드 *").fill(body["productCode"])
    dialog.get_by_label("브랜드 *").fill(body["brand"])
    dialog.get_by_label("카테고리 *").select_option(label=category_label)
    dialog.get_by_label("판매 가격(원) *").fill(str(body["price"]))
    dialog.get_by_label("판매 상태 *").select_option(body["status"])
    dialog.get_by_label("상품 설명").fill(body["description"])

    for i, opt in enumerate(body["options"], start=1):
        if i > 1:
            dialog.get_by_role("button", name="+ 옵션 추가").click()
        dialog.get_by_label(f"옵션 {i} 사이즈").fill(opt["size"])
        dialog.get_by_label(f"옵션 {i} 색상").fill(opt["color"])
        dialog.get_by_label(f"옵션 {i} 재고").fill(str(opt["stock"]))
    expect(dialog.get_by_test_id("admin-product-option-row")).to_have_count(len(body["options"]))


@dataclass
class Receiver:
    name: str = "김배송"
    phone: str = "010-2345-6789"
    zipcode: str = "06236"
    address1: str = "서울특별시 강남구 테헤란로 123"
    address2: str = "스포티브빌딩 5층"

    @property
    def shipping_address(self) -> str:
        """서버가 저장하는 배송지 문자열 형식 (API 명세 POST /orders 응답)."""
        return f"({self.zipcode}) {self.address1} {self.address2}"


def fill_checkout(page: Page, receiver: Receiver, card_number: str) -> None:
    """주문서의 배송지·테스트 카드번호를 입력한다 (주문자 이름·연락처는 회원 정보로 채워져 있다)."""
    ship = page.get_by_role("region", name="배송지")
    ship.get_by_label("받는 분").fill(receiver.name)
    ship.get_by_label("연락처").fill(receiver.phone)
    ship.get_by_label("우편번호").fill(receiver.zipcode)
    ship.get_by_label("주소", exact=True).fill(receiver.address1)
    ship.get_by_label("상세 주소").fill(receiver.address2)
    page.get_by_label("테스트 카드번호").fill(card_number)


def pay(page: Page, receiver: Receiver, card_number: str = "1111") -> tuple[dict, dict]:
    """주문서에서 배송지·카드번호를 넣고 결제한다. (주문 생성 응답, 결제 응답) 을 돌려준다."""
    fill_checkout(page, receiver, card_number)
    with page.expect_response(lambda r: r.url.endswith("/api/v1/payments") and r.request.method == "POST") as pay_info:
        with page.expect_response(lambda r: r.url.endswith("/api/v1/orders") and r.request.method == "POST") as order_info:
            page.get_by_role("button", name=re.compile(r"결제하기$")).click()
    order_res, pay_res = order_info.value, pay_info.value
    assert order_res.status == 201, f"주문 생성 API 응답 {order_res.status}: {order_res.text()}"
    assert pay_res.status == 200, f"결제 API 응답 {pay_res.status}: {pay_res.text()}"
    return order_res.json(), pay_res.json()
