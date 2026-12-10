"""SPORTIVE E2E 공통 설정 (pytest-playwright).

프론트엔드(5173)와 백엔드(8080)가 실행 중이어야 한다. 프론트엔드는 /api 를 백엔드로 넘긴다.

환경 변수
  BASE_URL        화면 주소 (기본 http://localhost:5173)
  ADMIN_LOGIN_ID  관리자 아이디 (기본 admin)
  TEST_PASSWORD   시드 계정 비밀번호 (기본: backend 설정 sportive.seed.test-password 의 기본값)
  PW_CHANNEL      실행할 브라우저. 로컬 기본값은 PC에 설치된 Chrome(chrome), CI 기본값은 Playwright 가 내려받은 Chromium.
                  msedge 로 Edge, chromium 으로 내려받은 Chromium 을 고를 수 있다.
  DB_PASSWORD     DB 확인용 PostgreSQL 비밀번호. 없으면 backend/src/main/resources/application-local.yml 의 값을 쓰고,
                  그것도 없으면 DB 확인만 건너뛴다. DB_HOST·DB_PORT·DB_NAME·DB_USERNAME (기본 localhost·5432·sportive·postgres)
"""

import os
import warnings
from collections.abc import Callable, Iterator

import pytest
from playwright.sync_api import Playwright

from support import ADMIN_ID, Api, Db, Member, Product, connect_db, product_input, unique_suffix


@pytest.fixture(scope="session")
def base_url(pytestconfig: pytest.Config) -> str:
    return pytestconfig.getoption("--base-url") or os.environ.get("BASE_URL", "http://localhost:5173")


@pytest.fixture(scope="session")
def browser_type_launch_args(browser_type_launch_args: dict, pytestconfig: pytest.Config) -> dict:
    # 명령줄 --browser-channel 이 있으면 그것을 따른다
    if pytestconfig.getoption("--browser-channel"):
        return browser_type_launch_args
    channel = os.environ.get("PW_CHANNEL") or ("chromium" if os.environ.get("CI") else "chrome")
    if channel == "chromium":
        return browser_type_launch_args
    return {**browser_type_launch_args, "channel": channel}


@pytest.fixture(scope="session")
def browser_context_args(browser_context_args: dict) -> dict:
    return {**browser_context_args, "locale": "ko-KR", "timezone_id": "Asia/Seoul"}


# ── 테스트 데이터 (기획서 6-4: 각 테스트가 API 로 직접 만든다) ──────────


@pytest.fixture(scope="session")
def api(playwright: Playwright, base_url: str) -> Iterator[Api]:
    """토큰 없는 API 호출기 (공개 API·회원가입·로그인)."""
    request = playwright.request.new_context()
    yield Api(request, base_url)
    request.dispose()


@pytest.fixture(scope="session")
def admin_api(api: Api) -> Api:
    login = api.login(ADMIN_ID)
    assert login["member"]["role"] == "ADMIN", f"{ADMIN_ID} 계정이 관리자가 아님"
    return api.as_token(login["accessToken"])


@pytest.fixture
def suffix() -> str:
    return unique_suffix()


@pytest.fixture
def member(api: Api, suffix: str) -> Member:
    """이 테스트만 쓰는 일반회원 — 빈 장바구니·주문 내역에서 시작한다."""
    login_id = f"e2e{suffix}"  # 영문 소문자·숫자 4~20자
    name = "테스트회원"
    phone = "010-9876-5432"
    m = api.signup(login_id, name, f"{login_id}@e2e.sportive.test", phone)
    token = api.login(login_id)["accessToken"]
    return Member(m["memberId"], login_id, name, phone, token, api.as_token(token))


@pytest.fixture
def created_products(admin_api: Api) -> Iterator[list[int]]:
    """테스트가 만든 상품 ID 목록. 끝나면 판매 중지해 쇼핑몰 목록에 남지 않게 한다 (데이터·주문 이력은 남는다)."""
    ids: list[int] = []
    yield ids
    for product_id in ids:
        try:
            admin_api.set_product_status(product_id, "STOPPED")
        except Exception as e:  # 정리 실패가 테스트 결과를 바꾸지 않게 한다
            warnings.warn(f"테스트 상품 {product_id} 판매 중지 실패: {e}")


@pytest.fixture
def make_product(admin_api: Api, suffix: str, created_products: list[int]) -> Callable[..., Product]:
    """관리자 API 로 상품을 등록하고 상세(옵션 ID 포함)를 돌려준다. 인자는 support.product_input 과 같다."""

    def make(**kwargs) -> Product:
        # 한 테스트에서 여러 개 만들면 두 번째부터 접미어에 번호를 붙인다 (상품 코드 중복 방지)
        n = len(created_products)
        body = product_input(f"{suffix}-{n}" if n else suffix, **kwargs)
        summary = admin_api.create_product(body)
        created_products.append(summary["productId"])
        detail = admin_api.product(summary["productId"])
        return Product(detail["productId"], detail["productCode"], detail["name"], detail["brand"], detail["price"], detail["options"])

    return make


@pytest.fixture(scope="session")
def db() -> Iterator[Db | None]:
    """DB 직접 조회 (기획서 6-1 DB 검증). 비밀번호가 없으면 None — DB 확인만 건너뛰고 API 확인은 그대로 한다."""
    conn = connect_db()
    if conn is None:
        warnings.warn("DB_PASSWORD 가 없어 DB 확인을 건너뜁니다 (API 로만 확인).")
        yield None
        return
    yield Db(conn)
    conn.close()
