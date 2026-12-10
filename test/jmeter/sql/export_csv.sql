-- JMeter 입력 CSV 만들기 (기획서 6-6 팁: 검색어·상품 ID 를 매번 다르게 넣어 캐시 효과를 줄인다)
-- generate_bulk.sql 다음에, test/jmeter/data 폴더에서 실행한다:
--   cd test/jmeter/data
--   psql -h localhost -U postgres -d sportive_perf -f ../sql/export_csv.sql
-- 옵션 ID 는 DB 마다 다르므로 데이터를 다시 만들면 이 파일도 다시 실행한다.

\set ON_ERROR_STOP on

-- PT-002 상품 목록: 카테고리(대·중분류) × 정렬 × 페이지 조합 2,000줄
\copy (SELECT c.category_id, s.sort, floor(random() * 10)::int AS page FROM generate_series(1, 2000) g CROSS JOIN LATERAL (SELECT category_id FROM category WHERE g > 0 ORDER BY random() LIMIT 1) c CROSS JOIN LATERAL (SELECT (ARRAY['latest','popular','priceAsc','priceDesc'])[1 + floor(random() * 4)::int] AS sort, g AS x) s) TO 'list_params.csv' WITH (FORMAT csv)

-- PT-003 상품 검색: 상품명 앞말 · 카테고리명 · 브랜드 · '앞말 카테고리명' 조합 (generate_bulk.sql 의 상품명 규칙)
\copy (SELECT k FROM (SELECT unnest(ARRAY['에어','스위프트','클래식','프로','울트라','라이트','파워','스톰','제로','맥스','플렉스','스피드']) AS k UNION SELECT name FROM category WHERE depth = 2 UNION SELECT unnest(ARRAY['AEROFIT','KINETIQ','PEAKLINE','SPORTIVE','STRIDEX','VOLTA']) UNION SELECT p || ' ' || c.name FROM unnest(ARRAY['에어','스위프트','클래식','프로','울트라','라이트','파워','스톰','제로','맥스','플렉스','스피드']) p CROSS JOIN category c WHERE c.depth = 2) t ORDER BY random()) TO 'keywords.csv' WITH (FORMAT csv)

-- PT-005 장바구니 · PT-006 주문: 판매 중이고 재고가 넉넉한(100개 이상) 옵션 5,000개
\copy (SELECT o.option_id FROM product_option o JOIN product p USING (product_id) WHERE p.status = 'ON_SALE' AND o.stock >= 100 ORDER BY random() LIMIT 5000) TO 'options.csv' WITH (FORMAT csv)

SELECT 'list_params.csv 2000줄 · keywords.csv · options.csv 5000줄 생성' AS 결과;
