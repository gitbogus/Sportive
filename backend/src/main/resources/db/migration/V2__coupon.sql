-- 쿠폰 (docs/design/coupon_point.md, CPN-001 ~ CPN-010)

CREATE TABLE coupon (
    coupon_id        BIGSERIAL PRIMARY KEY,
    name             VARCHAR(50)  NOT NULL,
    code             VARCHAR(20) UNIQUE,
    discount_type    VARCHAR(10)  NOT NULL CHECK (discount_type IN ('FIXED', 'PERCENT')),
    discount_value   INT          NOT NULL CHECK (discount_value > 0),
    max_discount     INT CHECK (max_discount > 0),
    min_order_amount INT          NOT NULL DEFAULT 0 CHECK (min_order_amount >= 0),
    valid_from       TIMESTAMPTZ  NOT NULL,
    valid_to         TIMESTAMPTZ  NOT NULL,
    valid_days       INT CHECK (valid_days > 0),
    issue_type       VARCHAR(10)  NOT NULL CHECK (issue_type IN ('ADMIN', 'CODE', 'SIGNUP')),
    total_quantity   INT CHECK (total_quantity > 0),
    issued_count     INT          NOT NULL DEFAULT 0,
    status           VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'STOPPED')),
    created_by       VARCHAR(20)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (valid_from <= valid_to),
    CHECK (discount_type <> 'PERCENT' OR discount_value <= 90),
    CHECK ((issue_type = 'CODE') = (code IS NOT NULL))
);

-- 회원이 받은 쿠폰. 기간 만료는 expires_at 으로 판단한다 (상태 컬럼은 사용 여부만)
CREATE TABLE member_coupon (
    member_coupon_id BIGSERIAL PRIMARY KEY,
    member_id        BIGINT      NOT NULL REFERENCES member (member_id),
    coupon_id        BIGINT      NOT NULL REFERENCES coupon (coupon_id),
    status           VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'USED')),
    expires_at       TIMESTAMPTZ NOT NULL,
    used_order_id    BIGINT REFERENCES orders (order_id),
    issued_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    used_at          TIMESTAMPTZ,
    UNIQUE (member_id, coupon_id),
    CHECK ((status = 'USED') = (used_order_id IS NOT NULL))
);
CREATE INDEX idx_member_coupon_member ON member_coupon (member_id, status, expires_at);

-- 주문에 적용한 쿠폰. total_amount = items_amount + shipping_fee - coupon_discount (카드 결제 금액)
ALTER TABLE orders
    ADD COLUMN member_coupon_id BIGINT REFERENCES member_coupon (member_coupon_id),
    ADD COLUMN coupon_name      VARCHAR(50),
    ADD COLUMN coupon_discount  INT NOT NULL DEFAULT 0 CHECK (coupon_discount >= 0);
