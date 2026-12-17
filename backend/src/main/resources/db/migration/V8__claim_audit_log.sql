-- 교환 · 반품 신청 (고도화 기획서 v1.2 CLM-001 ~ CLM-004, BR-030)
-- 관리자 작업 로그 (ADM-009 · ADM-010, BR-032)

-- 주문 상태 추가: 클레임 접수(CLAIM_REQUESTED), 회수 중(RETURNING)
ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK (status IN ('ORDERED', 'PAID', 'PAYMENT_FAILED', 'PREPARING', 'SHIPPING',
    'DELIVERED', 'CLAIM_REQUESTED', 'RETURNING', 'CONFIRMED', 'CANCELLED', 'REFUNDED'));

CREATE TABLE order_claim (
    claim_id      BIGSERIAL PRIMARY KEY,
    order_id      BIGINT       NOT NULL REFERENCES orders (order_id),
    type          VARCHAR(10)  NOT NULL CHECK (type IN ('EXCHANGE', 'RETURN')),
    reason        VARCHAR(20)  NOT NULL CHECK (reason IN ('CHANGE_OF_MIND', 'SIZE', 'DEFECT', 'WRONG_ITEM')),
    content       VARCHAR(500) NOT NULL,
    status        VARCHAR(10)  NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'COMPLETED')),
    reject_reason VARCHAR(200),
    return_fee    INT          NOT NULL DEFAULT 0 CHECK (return_fee >= 0),
    refund_amount INT,
    requested_by  VARCHAR(20)  NOT NULL,
    requested_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    processed_by  VARCHAR(20),
    processed_at  TIMESTAMPTZ,
    CHECK ((status = 'REJECTED') = (reject_reason IS NOT NULL)),
    CHECK (type = 'RETURN' OR return_fee = 0)
);
-- 주문 하나에 클레임은 한 번만 (BR-003 주문 단위 유지, 거절 후 재신청 불가)
CREATE UNIQUE INDEX uq_order_claim_order ON order_claim (order_id);
CREATE INDEX idx_order_claim_status ON order_claim (status, requested_at DESC);

-- 교환 품목: 주문 품목별로 바꿀 옵션 (같은 옵션이면 같은 상품으로 재발송)
CREATE TABLE order_claim_item (
    claim_id       BIGINT NOT NULL REFERENCES order_claim (claim_id),
    order_item_id  BIGINT NOT NULL REFERENCES order_item (order_item_id),
    old_option_id  BIGINT NOT NULL REFERENCES product_option (option_id),
    new_option_id  BIGINT NOT NULL REFERENCES product_option (option_id),
    PRIMARY KEY (claim_id, order_item_id)
);

-- 클레임 처리 결과를 회원 알림함으로 보낸다
ALTER TABLE notification DROP CONSTRAINT notification_type_check;
ALTER TABLE notification ADD CONSTRAINT notification_type_check CHECK (type IN ('RESTOCK', 'CLAIM'));

-- 관리자 작업 로그 (BR-032): 수정 · 삭제 불가
CREATE TABLE admin_audit_log (
    log_id         BIGSERIAL PRIMARY KEY,
    admin_id       BIGINT       NOT NULL REFERENCES member (member_id),
    admin_login_id VARCHAR(20)  NOT NULL,
    action         VARCHAR(40)  NOT NULL,
    target_type    VARCHAR(20)  NOT NULL CHECK (target_type IN ('PRODUCT', 'STOCK', 'ORDER', 'CLAIM', 'MEMBER', 'COUPON', 'POINT')),
    target_id      VARCHAR(40)  NOT NULL,
    summary        VARCHAR(200) NOT NULL,
    before_json    JSONB,
    after_json     JSONB,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_created ON admin_audit_log (created_at DESC, log_id DESC);
CREATE INDEX idx_audit_target ON admin_audit_log (target_type, target_id);
CREATE INDEX idx_audit_admin ON admin_audit_log (admin_id, created_at DESC);

CREATE FUNCTION admin_audit_log_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'admin_audit_log is append-only (BR-032)';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_admin_audit_log_immutable
    BEFORE UPDATE OR DELETE ON admin_audit_log
    FOR EACH ROW EXECUTE FUNCTION admin_audit_log_immutable();
