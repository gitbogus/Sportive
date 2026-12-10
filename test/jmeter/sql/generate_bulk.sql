-- SPORTIVE 대용량 성능 테스트 데이터 (기획서 1-7 대용량 데이터 구축 계획, 4-5 생성 전략)
--
-- 성능 테스트 전용 DB(sportive_perf)에서만 실행한다. 백엔드를 이 DB로 한 번 띄워
-- Flyway 스키마와 시드 데이터(admin, user1 …)가 만들어진 뒤에 실행해야 한다.
--
--   psql -h localhost -U postgres -d sportive_perf -v members=100000 -v products=100000 -v orders=1000000 -f generate_bulk.sql
--
-- 기획서 권장대로 1만 → 10만 → 100만 단계로 늘려 가며 측정한다 (단계를 바꿀 때는 DB 를 다시 만든다, README 참고).
--
-- 만드는 데이터
--   회원      perf1 … perfN  (비밀번호는 시드 계정과 같은 Test1234! — 성능 테스트 로그인에 사용)
--   상품      PRF-0000001 …  판매 중 90% · 판매 중지 10%, 상품마다 옵션 2개 (재고 0 약 5%)
--   주문      최근 2년에 분산, 주문당 상품 1~3개(평균 2), 상위 20% 상품에 주문 약 80%가 몰리도록 치우침
--   결제      주문과 1:1 (성공 95%, 실패 5%), 주문 상태 이력, 구매 확정 주문 상품의 약 30%에 리뷰
--
-- 주문번호는 백엔드와 같은 규칙(ORD-서울날짜-주문ID)으로 만들어 이후 API 로 생기는 주문과 겹치지 않는다.

\set ON_ERROR_STOP on
\timing on

\if :{?members}
\else
  \set members 100000
\endif
\if :{?products}
\else
  \set products 100000
\endif
\if :{?orders}
\else
  \set orders 1000000
\endif

\echo '회원' :members '/ 상품' :products '/ 주문' :orders

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM member WHERE login_id = 'user1') THEN
    RAISE EXCEPTION '시드 계정(user1)이 없습니다. 백엔드를 이 DB로 먼저 실행해 스키마와 시드 데이터를 만드세요.';
  END IF;
  IF EXISTS (SELECT 1 FROM member WHERE login_id = 'perf1') THEN
    RAISE EXCEPTION '이미 대용량 데이터가 있습니다. 단계를 바꾸려면 DB 를 다시 만드세요 (README 참고).';
  END IF;
END $$;

BEGIN;

-- ── 회원 ───────────────────────────────────────────────────────────
\echo '[1/8] 회원'
INSERT INTO member (login_id, password_hash, name, email, phone, role, status, created_at, updated_at)
SELECT 'perf' || g,
       (SELECT password_hash FROM member WHERE login_id = 'user1'),
       '성능회원' || g,
       'perf' || g || '@perf.sportive.test',
       '010-' || lpad((g / 10000 % 10000)::text, 4, '0') || '-' || lpad((g % 10000)::text, 4, '0'),
       'USER', 'ACTIVE',
       now() - random() * interval '730 days',
       now()
FROM generate_series(1, :members) AS g;

CREATE TEMP TABLE perf_member AS
SELECT row_number() OVER (ORDER BY member_id)::int AS idx, member_id, login_id, name, phone
FROM member WHERE login_id LIKE 'perf%';
CREATE UNIQUE INDEX ON perf_member (idx);

-- ── 상품 ───────────────────────────────────────────────────────────
\echo '[2/8] 상품'
CREATE TEMP TABLE perf_category AS
SELECT row_number() OVER (ORDER BY category_id)::int AS idx, category_id, parent_id, name
FROM category WHERE depth = 2;

WITH src AS (
  SELECT g,
         1 + floor(random() * (SELECT count(*) FROM perf_category))::int AS ci,
         (ARRAY['에어','스위프트','클래식','프로','울트라','라이트','파워','스톰','제로','맥스','플렉스','스피드'])[1 + floor(random() * 12)::int] AS pre,
         (ARRAY['EVO','X','2','플러스','엘리트','스포츠','레이서','투어'])[1 + floor(random() * 8)::int] AS suf,
         (ARRAY['AEROFIT','KINETIQ','PEAKLINE','SPORTIVE','STRIDEX','VOLTA'])[1 + floor(random() * 6)::int] AS brand,
         (10 + floor(random() * 290))::int * 1000 AS price,
         CASE WHEN random() < 0.9 THEN 'ON_SALE' ELSE 'STOPPED' END AS status,
         now() - random() * interval '730 days' AS created_at
  FROM generate_series(1, :products) AS g
)
INSERT INTO product (product_code, name, brand, price, category_id, status, description, created_at)
SELECT 'PRF-' || lpad(src.g::text, 7, '0'),
       src.pre || ' ' || c.name || ' ' || src.suf || ' ' || src.g,
       src.brand, src.price, c.category_id, src.status,
       src.brand || '의 ' || c.name || ' 상품입니다. 성능 테스트용 가상 데이터.',
       src.created_at
FROM src JOIN perf_category c ON c.idx = src.ci;

CREATE TEMP TABLE perf_product AS
SELECT row_number() OVER (ORDER BY p.product_id)::int AS idx, p.product_id, p.name, p.price, p.created_at, c.parent_id
FROM product p JOIN category c ON c.category_id = p.category_id
WHERE p.product_code LIKE 'PRF-%';
CREATE UNIQUE INDEX ON perf_product (idx);

-- ── 옵션 (상품당 2개: 같은 색상, 이웃한 두 사이즈) ·  입고 이력 ─────
\echo '[3/8] 옵션·재고'
INSERT INTO product_option (product_id, size, color, stock)
SELECT p.product_id, s.sizes[s.k + j], s.color,
       CASE WHEN random() < 0.05 THEN 0 ELSE 50 + floor(random() * 951)::int END
FROM perf_product p
CROSS JOIN LATERAL (
  SELECT CASE p.parent_id
           WHEN 1 THEN ARRAY['240','250','260','270','280']
           WHEN 2 THEN ARRAY['S','M','L','XL','XXL']
           WHEN 4 THEN ARRAY['3호','4호','5호','FREE']
           WHEN 5 THEN ARRAY['5호','6호','7호','FREE']
           ELSE ARRAY['S','M','L','FREE']
         END AS sizes,
         floor(random() * 3)::int + 0 * p.idx AS k,
         (ARRAY['블랙','화이트','네이비','그레이','레드','블루'])[1 + floor(random() * 6)::int + 0 * p.idx] AS color
) s
CROSS JOIN generate_series(1, 2) AS j;

CREATE TEMP TABLE perf_option AS
SELECT p.idx AS pidx,
       row_number() OVER (PARTITION BY o.product_id ORDER BY o.option_id)::int AS j,
       o.option_id, o.product_id, p.name AS product_name, o.color || ' / ' || o.size AS option_name, p.price, o.stock, p.created_at
FROM product_option o JOIN perf_product p ON p.product_id = o.product_id;
CREATE UNIQUE INDEX ON perf_option (pidx, j);

INSERT INTO inventory_history (option_id, change_qty, after_qty, type, reason, created_by, created_at)
SELECT option_id, stock, stock, 'IN', '대량 데이터 생성', 'admin', created_at FROM perf_option;

-- ── 주문 (금액은 주문 상품을 먼저 만든 뒤 합산) ──────────────────────
\echo '[4/8] 주문'
CREATE TEMP TABLE perf_order AS
SELECT nextval(pg_get_serial_sequence('orders', 'order_id')) AS order_id,
       1 + floor(random() * :members)::int AS midx,
       1 + floor(random() * 3)::int AS items,          -- 주문당 상품 1~3개 (평균 2)
       random() AS u,
       now() - random() * interval '730 days' AS ordered_at,
       random() < 0.6 AS from_cart
FROM generate_series(1, :orders);
ALTER TABLE perf_order ADD COLUMN status varchar(20);
UPDATE perf_order SET status = CASE
    WHEN u < 0.05 THEN 'PAYMENT_FAILED'                       -- 결제 실패 5%
    WHEN u < 0.08 THEN 'REFUNDED'
    WHEN ordered_at > now() - interval '2 days' THEN 'PAID'
    WHEN ordered_at > now() - interval '4 days' THEN 'PREPARING'
    WHEN ordered_at > now() - interval '7 days' THEN 'SHIPPING'
    WHEN ordered_at > now() - interval '14 days' THEN 'DELIVERED'
    ELSE 'CONFIRMED' END;
CREATE UNIQUE INDEX ON perf_order (order_id);

-- 상품 고르기: power(random(), 7) 로 앞쪽 상품에 치우치게 → 상위 20% 상품이 주문의 약 80%
CREATE TEMP TABLE perf_item AS
SELECT o.order_id, po.product_id, po.option_id, po.product_name, po.option_name, po.price AS unit_price, r.q AS quantity, po.price * r.q AS line_amount
FROM perf_order o
CROSS JOIN LATERAL generate_series(1, o.items) AS i
CROSS JOIN LATERAL (
  SELECT 1 + floor(:products * power(random(), 7))::int AS pidx,
         1 + floor(random() * 2)::int AS j,
         CASE WHEN random() < 0.85 THEN 1 ELSE 2 END AS q,
         i AS ii
) r
JOIN perf_option po ON po.pidx = r.pidx AND po.j = r.j;

INSERT INTO orders (order_id, order_no, member_id, status, items_amount, shipping_fee, total_amount,
                    receiver_name, receiver_phone, shipping_address, tracking_no, from_cart, is_test, ordered_at)
SELECT o.order_id,
       -- 백엔드의 String.format("%06d") 과 같게: 6자리보다 길면 자르지 않는다 (lpad 는 길면 잘라 버린다)
       'ORD-' || to_char(o.ordered_at AT TIME ZONE 'Asia/Seoul', 'YYYYMMDD') || '-'
             || CASE WHEN o.order_id < 1000000 THEN lpad(o.order_id::text, 6, '0') ELSE o.order_id::text END,
       m.member_id, o.status,
       s.amount,
       CASE WHEN s.amount >= 50000 THEN 0 ELSE 3000 END,
       s.amount + CASE WHEN s.amount >= 50000 THEN 0 ELSE 3000 END,
       m.name, m.phone, '(06236) 서울특별시 강남구 테헤란로 123 스포티브빌딩 5층',
       CASE WHEN o.status IN ('PREPARING','SHIPPING','DELIVERED','CONFIRMED') THEN 'SPT' || lpad(o.order_id::text, 10, '0') END,
       o.from_cart, false, o.ordered_at
FROM perf_order o
JOIN perf_member m ON m.idx = o.midx
JOIN (SELECT order_id, sum(line_amount)::int AS amount FROM perf_item GROUP BY order_id) s ON s.order_id = o.order_id;

\echo '[5/8] 주문 상품'
INSERT INTO order_item (order_id, product_id, option_id, product_name, option_name, unit_price, quantity, line_amount)
SELECT order_id, product_id, option_id, product_name, option_name, unit_price, quantity, line_amount FROM perf_item;

-- ── 결제 · 주문 상태 이력 ─────────────────────────────────────────
\echo '[6/8] 결제·상태 이력'
INSERT INTO payment (order_id, idempotency_key, amount, card_last4, status, fail_reason, paid_at)
SELECT o.order_id, 'perf-' || o.order_id, o.total_amount,
       CASE WHEN o.status = 'PAYMENT_FAILED' THEN '2222' ELSE '1111' END,
       CASE o.status WHEN 'PAYMENT_FAILED' THEN 'FAILED' WHEN 'REFUNDED' THEN 'CANCELLED' ELSE 'SUCCESS' END,
       CASE WHEN o.status = 'PAYMENT_FAILED' THEN 'CARD_DECLINED' END,
       o.ordered_at + interval '1 minute'
FROM orders o JOIN perf_order p ON p.order_id = o.order_id;

INSERT INTO order_status_history (order_id, from_status, to_status, changed_by, changed_at)
SELECT o.order_id, NULL, 'ORDERED', m.login_id, o.ordered_at
FROM perf_order o JOIN perf_member m ON m.idx = o.midx
UNION ALL
SELECT o.order_id, 'ORDERED', CASE WHEN o.status = 'PAYMENT_FAILED' THEN 'PAYMENT_FAILED' ELSE 'PAID' END, 'SYSTEM', o.ordered_at + interval '1 minute'
FROM perf_order o
UNION ALL
SELECT o.order_id, 'PAID', o.status, CASE WHEN o.status = 'CONFIRMED' THEN m.login_id ELSE 'admin' END, o.ordered_at + interval '2 days'
FROM perf_order o JOIN perf_member m ON m.idx = o.midx
WHERE o.status NOT IN ('PAID', 'PAYMENT_FAILED');

-- ── 리뷰 (구매 확정 주문 상품의 약 30%) ───────────────────────────
\echo '[7/8] 리뷰'
INSERT INTO review (product_id, order_item_id, member_id, rating, content, created_at, updated_at)
SELECT oi.product_id, oi.order_item_id, o.member_id,
       CASE WHEN r.u < 0.50 THEN 5 WHEN r.u < 0.80 THEN 4 WHEN r.u < 0.92 THEN 3 WHEN r.u < 0.97 THEN 2 ELSE 1 END,
       (ARRAY['가볍고 편해서 자주 손이 가요.','사이즈가 정사이즈라 만족합니다.','배송이 빠르고 포장도 깔끔했어요.',
              '생각보다 조금 작게 나온 것 같아요.','가격 대비 품질이 좋습니다. 재구매 의사 있어요.','색상이 사진과 거의 같아요.'])[1 + floor(r.v * 6)::int],
       o.ordered_at + interval '10 days', o.ordered_at + interval '10 days'
FROM order_item oi
JOIN orders o ON o.order_id = oi.order_id
JOIN perf_order p ON p.order_id = o.order_id
CROSS JOIN LATERAL (SELECT random() AS u, random() AS v, oi.order_item_id AS x) r
WHERE o.status = 'CONFIRMED' AND random() < 0.3;

-- ── 판매량 (인기순 정렬에 쓰임) ───────────────────────────────────
\echo '[8/8] 판매량'
UPDATE product p SET sales_count = s.qty
FROM (SELECT oi.product_id, sum(oi.quantity)::int AS qty
      FROM perf_item oi JOIN perf_order o ON o.order_id = oi.order_id
      WHERE o.status NOT IN ('PAYMENT_FAILED', 'REFUNDED')
      GROUP BY oi.product_id) s
WHERE p.product_id = s.product_id;

COMMIT;

\echo 'ANALYZE'
ANALYZE;

SELECT 'member' AS 테이블, count(*) AS 건수 FROM member
UNION ALL SELECT 'product', count(*) FROM product
UNION ALL SELECT 'product_option', count(*) FROM product_option
UNION ALL SELECT 'orders', count(*) FROM orders
UNION ALL SELECT 'order_item', count(*) FROM order_item
UNION ALL SELECT 'payment', count(*) FROM payment
UNION ALL SELECT 'order_status_history', count(*) FROM order_status_history
UNION ALL SELECT 'review', count(*) FROM review;
