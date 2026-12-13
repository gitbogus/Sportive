-- 찜 (고도화 기획서 v1.2 WSH-001 ~ WSH-004, BR-028)

CREATE TABLE wishlist (
    wish_id    BIGSERIAL PRIMARY KEY,
    member_id  BIGINT      NOT NULL REFERENCES member (member_id),
    product_id BIGINT      NOT NULL REFERENCES product (product_id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (member_id, product_id)
);
CREATE INDEX idx_wishlist_member ON wishlist (member_id, created_at DESC, wish_id DESC);

-- 상품 상세의 찜 수 (WSH-003). 찜 추가·해제와 같은 트랜잭션에서 증감한다
ALTER TABLE product ADD COLUMN wish_count INT NOT NULL DEFAULT 0 CHECK (wish_count >= 0);
