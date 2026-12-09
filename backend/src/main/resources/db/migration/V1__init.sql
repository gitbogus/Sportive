-- SPORTIVE 초기 스키마 (PostgreSQL)
-- 시간은 모두 timestamptz(UTC 저장), 날짜 집계는 Asia/Seoul 기준으로 변환한다.

CREATE TABLE member (
    member_id     BIGSERIAL PRIMARY KEY,
    login_id      VARCHAR(20)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    name          VARCHAR(20)  NOT NULL,
    email         VARCHAR(100) NOT NULL UNIQUE,
    phone         VARCHAR(13)  NOT NULL,
    role          VARCHAR(10)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    status        VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'WITHDRAWN')),
    fail_count    INT          NOT NULL DEFAULT 0,
    locked_until  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE member_address (
    member_id BIGINT PRIMARY KEY REFERENCES member (member_id),
    recipient VARCHAR(20)  NOT NULL,
    phone     VARCHAR(13)  NOT NULL,
    zipcode   VARCHAR(5)   NOT NULL,
    address1  VARCHAR(200) NOT NULL,
    address2  VARCHAR(200) NOT NULL DEFAULT ''
);

CREATE TABLE category (
    category_id BIGINT PRIMARY KEY,
    parent_id   BIGINT REFERENCES category (category_id),
    name        VARCHAR(50) NOT NULL,
    depth       INT         NOT NULL CHECK (depth IN (1, 2)),
    sort_order  INT         NOT NULL DEFAULT 0
);

CREATE TABLE product (
    product_id   BIGSERIAL PRIMARY KEY,
    product_code VARCHAR(30)  NOT NULL UNIQUE,
    name         VARCHAR(100) NOT NULL,
    brand        VARCHAR(50)  NOT NULL,
    price        INT          NOT NULL CHECK (price > 0),
    category_id  BIGINT       NOT NULL REFERENCES category (category_id),
    status       VARCHAR(10)  NOT NULL DEFAULT 'ON_SALE' CHECK (status IN ('ON_SALE', 'STOPPED')),
    sales_count  INT          NOT NULL DEFAULT 0,
    description  TEXT         NOT NULL DEFAULT '',
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_product_category ON product (category_id);
CREATE INDEX idx_product_status_created ON product (status, created_at DESC);

CREATE TABLE product_option (
    option_id   BIGSERIAL PRIMARY KEY,
    product_id  BIGINT      NOT NULL REFERENCES product (product_id),
    size        VARCHAR(20) NOT NULL,
    color       VARCHAR(20) NOT NULL,
    extra_price INT         NOT NULL DEFAULT 0,
    stock       INT         NOT NULL DEFAULT 0 CHECK (stock >= 0),
    UNIQUE (product_id, size, color)
);
CREATE INDEX idx_option_product ON product_option (product_id);

CREATE TABLE cart_item (
    cart_item_id BIGSERIAL PRIMARY KEY,
    member_id    BIGINT      NOT NULL REFERENCES member (member_id),
    option_id    BIGINT      NOT NULL REFERENCES product_option (option_id),
    quantity     INT         NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (member_id, option_id)
);

CREATE TABLE orders (
    order_id         BIGSERIAL PRIMARY KEY,
    order_no         VARCHAR(30)  NOT NULL UNIQUE,
    member_id        BIGINT       NOT NULL REFERENCES member (member_id),
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('ORDERED', 'PAID', 'PAYMENT_FAILED', 'PREPARING', 'SHIPPING',
                                                            'DELIVERED', 'CONFIRMED', 'CANCELLED', 'REFUNDED')),
    items_amount     INT          NOT NULL,
    shipping_fee     INT          NOT NULL,
    total_amount     INT          NOT NULL,
    receiver_name    VARCHAR(20)  NOT NULL,
    receiver_phone   VARCHAR(13)  NOT NULL,
    shipping_address VARCHAR(420) NOT NULL,
    tracking_no      VARCHAR(20),
    from_cart        BOOLEAN      NOT NULL DEFAULT FALSE,
    is_test          BOOLEAN      NOT NULL DEFAULT FALSE,
    ordered_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_orders_member ON orders (member_id, ordered_at DESC);
CREATE INDEX idx_orders_ordered_at ON orders (ordered_at);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_item (
    order_item_id BIGSERIAL PRIMARY KEY,
    order_id      BIGINT       NOT NULL REFERENCES orders (order_id),
    product_id    BIGINT       NOT NULL REFERENCES product (product_id),
    option_id     BIGINT       NOT NULL REFERENCES product_option (option_id),
    product_name  VARCHAR(100) NOT NULL,
    option_name   VARCHAR(50)  NOT NULL,
    unit_price    INT          NOT NULL,
    quantity      INT          NOT NULL CHECK (quantity > 0),
    line_amount   INT          NOT NULL
);
CREATE INDEX idx_order_item_order ON order_item (order_id);

CREATE TABLE order_status_history (
    history_id  BIGSERIAL PRIMARY KEY,
    order_id    BIGINT      NOT NULL REFERENCES orders (order_id),
    from_status VARCHAR(20),
    to_status   VARCHAR(20) NOT NULL,
    changed_by  VARCHAR(20) NOT NULL,
    changed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_history_order ON order_status_history (order_id);

CREATE TABLE payment (
    payment_id      BIGSERIAL PRIMARY KEY,
    order_id        BIGINT      NOT NULL REFERENCES orders (order_id),
    idempotency_key VARCHAR(64) NOT NULL UNIQUE,
    amount          INT         NOT NULL,
    card_last4      VARCHAR(4)  NOT NULL,
    status          VARCHAR(10) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED', 'CANCELLED')),
    fail_reason     VARCHAR(30),
    paid_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_payment_order ON payment (order_id);
-- 한 주문에 성공 결제는 하나만
CREATE UNIQUE INDEX uq_payment_success_per_order ON payment (order_id) WHERE status = 'SUCCESS';

CREATE TABLE review (
    review_id     BIGSERIAL PRIMARY KEY,
    product_id    BIGINT      NOT NULL REFERENCES product (product_id),
    order_item_id BIGINT      NOT NULL UNIQUE REFERENCES order_item (order_item_id),
    member_id     BIGINT      NOT NULL REFERENCES member (member_id),
    rating        INT         NOT NULL CHECK (rating BETWEEN 1 AND 5),
    content       VARCHAR(1000) NOT NULL,
    is_hidden     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_review_product ON review (product_id, created_at DESC);

CREATE TABLE notice (
    notice_id  BIGSERIAL PRIMARY KEY,
    title      VARCHAR(100) NOT NULL,
    content    TEXT         NOT NULL,
    is_pinned  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE inquiry (
    inquiry_id  BIGSERIAL PRIMARY KEY,
    member_id   BIGINT       NOT NULL REFERENCES member (member_id),
    type        VARCHAR(10)  NOT NULL CHECK (type IN ('ORDER', 'DELIVERY', 'PRODUCT', 'ETC')),
    title       VARCHAR(100) NOT NULL,
    content     TEXT         NOT NULL,
    order_no    VARCHAR(30),
    answer      TEXT,
    answered_at TIMESTAMPTZ,
    status      VARCHAR(10)  NOT NULL DEFAULT 'WAITING' CHECK (status IN ('WAITING', 'ANSWERED')),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_inquiry_member ON inquiry (member_id);

CREATE TABLE inventory_history (
    history_id BIGSERIAL PRIMARY KEY,
    option_id  BIGINT      NOT NULL REFERENCES product_option (option_id),
    change_qty INT         NOT NULL,
    after_qty  INT         NOT NULL,
    type       VARCHAR(10) NOT NULL CHECK (type IN ('IN', 'ORDER', 'CANCEL', 'ADJUST')),
    order_no   VARCHAR(30),
    reason     VARCHAR(200),
    created_by VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_inventory_history_option ON inventory_history (option_id, history_id DESC);

-- 카테고리는 고정 마스터 데이터
INSERT INTO category (category_id, parent_id, name, depth, sort_order) VALUES
    (1, NULL, '운동화', 1, 1), (2, NULL, '트레이닝복', 1, 2), (3, NULL, '모자', 1, 3),
    (4, NULL, '축구용품', 1, 4), (5, NULL, '농구용품', 1, 5), (6, NULL, '기타 스포츠용품', 1, 6),
    (11, 1, '러닝화', 2, 1), (12, 1, '농구화', 2, 2), (13, 1, '축구화', 2, 3), (14, 1, '트레이닝화', 2, 4),
    (21, 2, '상의', 2, 1), (22, 2, '하의', 2, 2), (23, 2, '세트', 2, 3), (24, 2, '바람막이', 2, 4),
    (31, 3, '볼캡', 2, 1), (32, 3, '러닝캡', 2, 2), (33, 3, '버킷햇', 2, 3),
    (41, 4, '축구공', 2, 1), (42, 4, '보호대', 2, 2), (43, 4, '축구 양말', 2, 3),
    (51, 5, '농구공', 2, 1), (52, 5, '농구화', 2, 2), (53, 5, '보호대', 2, 3),
    (61, 6, '스포츠 가방', 2, 1), (62, 6, '물병', 2, 2), (63, 6, '장갑', 2, 3);
