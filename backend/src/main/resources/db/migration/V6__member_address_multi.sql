-- 배송지 여러 개 (고도화 기획서 v1.2 UX-005)
-- member_address 는 member_id 가 PK(회원당 1개)였다. address_id PK + 배송지 이름 + 기본 배송지 표시로 바꾼다.
-- 순서: 새 테이블 생성 → 기존 행을 기본 배송지로 이관 → 건수 검증 → 교체

CREATE TABLE member_address_new (
    address_id BIGSERIAL PRIMARY KEY,
    member_id  BIGINT       NOT NULL REFERENCES member (member_id),
    alias      VARCHAR(20)  NOT NULL,
    recipient  VARCHAR(20)  NOT NULL,
    phone      VARCHAR(13)  NOT NULL,
    zipcode    VARCHAR(5)   NOT NULL,
    address1   VARCHAR(200) NOT NULL,
    address2   VARCHAR(200) NOT NULL DEFAULT '',
    is_default BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO member_address_new (member_id, alias, recipient, phone, zipcode, address1, address2, is_default)
SELECT member_id, '기본 배송지', recipient, phone, zipcode, address1, address2, TRUE
FROM member_address ORDER BY member_id;

DO $$
DECLARE
    old_count BIGINT;
    new_count BIGINT;
BEGIN
    SELECT COUNT(*) INTO old_count FROM member_address;
    SELECT COUNT(*) INTO new_count FROM member_address_new WHERE is_default;
    IF old_count <> new_count THEN
        RAISE EXCEPTION '배송지 이관 건수 불일치: 기존 %, 이관 %', old_count, new_count;
    END IF;
END $$;

DROP TABLE member_address;
ALTER TABLE member_address_new RENAME TO member_address;
ALTER SEQUENCE member_address_new_address_id_seq RENAME TO member_address_address_id_seq;
ALTER INDEX member_address_new_pkey RENAME TO member_address_pkey;

CREATE INDEX idx_member_address_member ON member_address (member_id, address_id);
-- 기본 배송지는 회원당 하나
CREATE UNIQUE INDEX uq_member_address_default ON member_address (member_id) WHERE is_default;
