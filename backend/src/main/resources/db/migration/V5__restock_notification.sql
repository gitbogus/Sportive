-- 재입고 알림 · 알림함 (고도화 기획서 v1.2 RST-001 ~ RST-004, BR-029)

CREATE TABLE restock_request (
    request_id  BIGSERIAL PRIMARY KEY,
    member_id   BIGINT      NOT NULL REFERENCES member (member_id),
    option_id   BIGINT      NOT NULL REFERENCES product_option (option_id),
    status      VARCHAR(10) NOT NULL DEFAULT 'WAITING' CHECK (status IN ('WAITING', 'NOTIFIED', 'CANCELLED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    notified_at TIMESTAMPTZ,
    CHECK ((status = 'NOTIFIED') = (notified_at IS NOT NULL))
);
-- 같은 옵션에 진행 중인 신청은 하나만
CREATE UNIQUE INDEX uq_restock_waiting ON restock_request (member_id, option_id) WHERE status = 'WAITING';
CREATE INDEX idx_restock_option_waiting ON restock_request (option_id) WHERE status = 'WAITING';

CREATE TABLE notification (
    notification_id BIGSERIAL PRIMARY KEY,
    member_id       BIGINT       NOT NULL REFERENCES member (member_id),
    type            VARCHAR(20)  NOT NULL CHECK (type IN ('RESTOCK')),
    title           VARCHAR(50)  NOT NULL,
    message         VARCHAR(200) NOT NULL,
    link_url        VARCHAR(200),
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_notification_member ON notification (member_id, created_at DESC, notification_id DESC);
CREATE INDEX idx_notification_unread ON notification (member_id) WHERE read_at IS NULL;
