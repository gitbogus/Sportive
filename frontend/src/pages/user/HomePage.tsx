// U-001 메인 페이지
import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { productApi } from '../../api';
import { qk, useCategories } from '../../hooks/queries';
import { ProductCard } from '../../components/ProductCard';
import { RecentlyViewedSection } from '../../components/RecentlyViewed';
import { ErrorState, SkeletonGrid } from '../../components/ui';
import { CATEGORY_LABEL_EN } from '../../utils/categories';
import { errorMessage } from '../../api/client';

const BANNERS = [
  { eyebrow: 'RUNNING COLLECTION', title: <>더 멀리,<br /><em>더 가볍게.</em></>, desc: '새 시즌 러닝화로 기록을 갈아치우세요. 쿠셔닝부터 레이싱까지.', cta: '러닝화 보기', to: '/products?category=11', visual: 'RUN' },
  { eyebrow: 'HOOP SEASON', title: <>코트를<br /><em>지배하라.</em></>, desc: '농구화·농구공·보호대까지, 시즌 준비를 한 번에.', cta: '농구용품 보기', to: '/products?category=5', visual: 'HOOP' },
  { eyebrow: 'TRAINING WEAR', title: <>움직임에<br /><em>한계는 없다.</em></>, desc: '가볍고 통기성 좋은 트레이닝복 신상품을 만나보세요.', cta: '신상품 보기', to: '/products?category=2&sort=latest', visual: 'MOVE' },
  { eyebrow: 'FREE SHIPPING', title: <>5만 원 이상<br /><em>무료배송.</em></>, desc: '지금 가장 많이 팔리는 BEST 상품을 확인하세요.', cta: 'BEST 보기', to: '/products?sort=popular', visual: 'BEST' },
];

function HeroBanner() {
  const [idx, setIdx] = useState(0);
  const [paused, setPaused] = useState(false);
  const navigate = useNavigate();

  useEffect(() => {
    if (paused) return;
    const t = setInterval(() => setIdx((i) => (i + 1) % BANNERS.length), 5000);
    return () => clearInterval(t);
  }, [paused]);

  const b = BANNERS[idx];
  return (
    <section className="hero" aria-roledescription="carousel" aria-label="프로모션" onMouseEnter={() => setPaused(true)} onMouseLeave={() => setPaused(false)}>
      <div className="container">
        <button type="button" className="hero__slide" onClick={() => navigate(b.to)} data-testid="main-banner" data-banner-index={idx} aria-label={`${b.eyebrow} — ${b.cta}`}>
          <div>
            <p className="hero__eyebrow">{b.eyebrow}</p>
            <h1 className="hero__title">{b.title}</h1>
            <p className="hero__desc">{b.desc}</p>
            <span className="btn btn--accent">{b.cta} →</span>
          </div>
          <div className="hero__visual" aria-hidden="true">
            {b.visual}
          </div>
        </button>
      </div>
      <div className="hero__dots">
        {BANNERS.map((x, i) => (
          <button key={x.eyebrow} type="button" aria-label={`${i + 1}번 배너`} aria-current={i === idx} onClick={() => setIdx(i)} />
        ))}
      </div>
      <div className="hero__arrows">
        <button type="button" aria-label="이전 배너" onClick={() => setIdx((i) => (i - 1 + BANNERS.length) % BANNERS.length)}>
          ‹
        </button>
        <button type="button" aria-label="다음 배너" onClick={() => setIdx((i) => (i + 1) % BANNERS.length)}>
          ›
        </button>
      </div>
    </section>
  );
}

function ProductSection({ title, sub, sort, testId, ranked }: { title: string; sub: string; sort: 'popular' | 'latest'; testId: string; ranked?: boolean }) {
  const params = { sort, size: 8, page: 0 } as const;
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: qk.products(params), queryFn: () => productApi.list(params) });
  return (
    <section className="section container" data-testid={testId}>
      <div className="section__head">
        <h2 className="section__title">
          {title}
          <small>{sub}</small>
        </h2>
        <Link to={`/products?sort=${sort}`} className="section__more">
          전체보기
        </Link>
      </div>
      {isLoading && <SkeletonGrid count={8} />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data && (
        <div className="product-grid">
          {data.content.map((p, i) => (
            <ProductCard key={p.productId} product={p} rank={ranked ? i + 1 : undefined} />
          ))}
        </div>
      )}
    </section>
  );
}

export default function HomePage() {
  const { data: categories } = useCategories();
  return (
    <>
      <HeroBanner />
      <RecentlyViewedSection />
      <ProductSection title="BEST" sub="지금 가장 많이 팔리는 상품" sort="popular" testId="main-best-section" ranked />
      <section className="section container" data-testid="main-category-section">
        <div className="section__head">
          <h2 className="section__title">
            CATEGORY
            <small>종목별로 찾아보기</small>
          </h2>
        </div>
        <div className="category-tiles">
          {categories?.map((c) => (
            <Link key={c.categoryId} to={`/products?category=${c.categoryId}`} className="category-tile" data-testid={`main-category-${c.categoryId}`}>
              <span className="category-tile__en">{CATEGORY_LABEL_EN[c.categoryId]}</span>
              <span className="category-tile__name">{c.name}</span>
              <span className="category-tile__arrow" aria-hidden="true">
                →
              </span>
            </Link>
          ))}
        </div>
      </section>
      <ProductSection title="NEW" sub="새로 들어온 상품" sort="latest" testId="main-new-section" />
      <div className="container">
        <div className="promo-band">
          <div>
            <h2>가상 결제로 마음껏 테스트하세요</h2>
            <p>테스트 카드 1111(성공) · 2222(실패) · 3333(5초 지연) — 실제 결제는 이루어지지 않습니다.</p>
          </div>
          <Link to="/support" className="btn btn--primary">
            이용 안내 보기
          </Link>
        </div>
      </div>
    </>
  );
}
