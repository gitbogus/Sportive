-- MEM-011 · BR-026: Refresh 토큰 (원문은 HttpOnly 쿠키로만 전달, DB 에는 SHA-256 해시만 저장)
-- 회전: 쓸 때마다 새 토큰을 발급하고 이전 토큰은 used_at 표시. 이미 쓰였거나 폐기된 토큰이 다시 오면 그 회원의 토큰을 모두 폐기한다.
CREATE TABLE refresh_token (
    token_id   BIGSERIAL PRIMARY KEY,
    member_id  BIGINT      NOT NULL REFERENCES member (member_id),
    token_hash CHAR(64)    NOT NULL UNIQUE,
    family_id  UUID        NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    used_at    TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX idx_refresh_token_member_live ON refresh_token (member_id) WHERE revoked_at IS NULL;
CREATE INDEX idx_refresh_token_family ON refresh_token (family_id);
CREATE INDEX idx_refresh_token_expires ON refresh_token (expires_at);

-- ORD-007 자동 구매 확정: 배송 완료 시각을 상태 이력에서 찾는다
CREATE INDEX idx_order_history_to_status ON order_status_history (to_status, changed_at);
