-- 적립금 (docs/design/coupon_point.md PNT-001 ~ PNT-009, BR-014 · 015 · 020 · 021, 고도화 기획서 v1.2 4-2)

-- 현재 잔액. 원장(point_history) 합계와 항상 같아야 한다
ALTER TABLE member
    ADD COLUMN point_balance INT NOT NULL DEFAULT 0 CHECK (point_balance >= 0);

-- 적립금 원장. EARN 행은 remaining(아직 안 쓴 금액)과 expires_at 을 가져 FIFO 차감 · 소멸 대상이 된다
CREATE TABLE point_history (
    point_history_id BIGSERIAL PRIMARY KEY,
    member_id        BIGINT       NOT NULL REFERENCES member (member_id),
    type             VARCHAR(10)  NOT NULL CHECK (type IN ('EARN', 'USE', 'RESTORE', 'EXPIRE', 'REVOKE')),
    reason           VARCHAR(20)  NOT NULL,
    memo             VARCHAR(100),
    amount           INT          NOT NULL CHECK (amount <> 0),
    balance_after    INT          NOT NULL CHECK (balance_after >= 0),
    remaining        INT CHECK (remaining >= 0),
    expires_at       TIMESTAMPTZ,
    order_id         BIGINT REFERENCES orders (order_id),
    -- 같은 사유로 두 번 적립되지 않게 하는 키 (예: SIGNUP, REVIEW:123, PURCHASE:456)
    ref_key          VARCHAR(40),
    created_by       VARCHAR(20)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK ((type = 'EARN') = (remaining IS NOT NULL AND expires_at IS NOT NULL)),
    CHECK ((type IN ('EARN', 'RESTORE')) = (amount > 0))
);
CREATE INDEX idx_point_history_member ON point_history (member_id, created_at DESC, point_history_id DESC);
CREATE INDEX idx_point_history_fifo ON point_history (member_id, expires_at, point_history_id) WHERE type = 'EARN' AND remaining > 0;
CREATE INDEX idx_point_history_order ON point_history (order_id) WHERE order_id IS NOT NULL;
CREATE UNIQUE INDEX uq_point_history_ref ON point_history (member_id, ref_key) WHERE ref_key IS NOT NULL;

-- 어느 적립분에서 얼마를 썼는지 (환불 복구용, BR-021)
CREATE TABLE point_usage (
    use_history_id  BIGINT NOT NULL REFERENCES point_history (point_history_id),
    earn_history_id BIGINT NOT NULL REFERENCES point_history (point_history_id),
    amount          INT    NOT NULL CHECK (amount > 0),
    PRIMARY KEY (use_history_id, earn_history_id)
);

-- 주문의 적립금 사용 · 구매 적립. total_amount = items_amount + shipping_fee - coupon_discount - point_used
ALTER TABLE orders
    ADD COLUMN point_used   INT NOT NULL DEFAULT 0 CHECK (point_used >= 0),
    ADD COLUMN point_earned INT NOT NULL DEFAULT 0 CHECK (point_earned >= 0);
