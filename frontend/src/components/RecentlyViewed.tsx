// RCV-002 최근 본 상품 — 메인 영역(기록이 없으면 숨김) · 마이페이지 탭
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { productApi } from '../api';
import { errorMessage } from '../api/client';
import { useAuth } from '../hooks/useAuth';
import { clearRecentlyViewed, removeRecentlyViewed, useRecentlyViewedIds } from '../utils/recentlyViewed';
import { ProductCard } from './ProductCard';
import { EmptyState, ErrorState, SkeletonGrid } from './ui';

function useRecentProducts() {
  const ids = useRecentlyViewedIds();
  const query = useQuery({
    queryKey: ['recently-viewed', ids],
    queryFn: () => productApi.batch(ids),
    enabled: ids.length > 0,
    placeholderData: keepPreviousData,
    staleTime: 60_000,
  });
  return { ids, ...query };
}

/** 메인: 최근 본 상품 최대 8개. 기록이 없거나 모두 판매 종료면 영역을 숨긴다 */
export function RecentlyViewedSection() {
  const { member } = useAuth();
  const { ids, data } = useRecentProducts();
  const products = (data ?? []).slice(0, 8);
  if (ids.length === 0 || products.length === 0) return null;
  return (
    <section className="section container" data-testid="main-recent-section">
      <div className="section__head">
        <h2 className="section__title">
          RECENTLY VIEWED
          <small>최근 본 상품</small>
        </h2>
        {member?.role === 'USER' && (
          <Link to="/mypage?tab=recent" className="section__more">
            전체보기
          </Link>
        )}
      </div>
      <div className="product-grid">
        {products.map((p) => (
          <ProductCard key={p.productId} product={p} />
        ))}
      </div>
    </section>
  );
}

/** 마이페이지 "최근 본 상품" 탭: 최대 20개, 개별 · 전체 삭제 */
export function RecentlyViewedPanel() {
  const { ids, data, isLoading, isError, error, refetch } = useRecentProducts();
  const products = ids.length === 0 ? [] : data ?? [];
  return (
    <section aria-labelledby="recent-title">
      <h2 id="recent-title" className="panel-title" style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
        최근 본 상품 <span className="muted">{products.length}개 · 최대 20개</span>
        {ids.length > 0 && (
          <button
            type="button"
            className="link-btn"
            style={{ marginLeft: 'auto', fontSize: 14 }}
            onClick={() => window.confirm('최근 본 상품 기록을 모두 지울까요?') && clearRecentlyViewed()}
            data-testid="mypage-recent-clear-btn"
          >
            전체 삭제
          </button>
        )}
      </h2>
      <p className="muted" style={{ marginTop: -8 }}>
        이 브라우저에서 본 상품만 표시됩니다. 판매가 끝난 상품은 목록에서 빠집니다.
      </p>
      {ids.length > 0 && isLoading && <SkeletonGrid count={4} />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {!isLoading && !isError && products.length === 0 && (
        <EmptyState
          testId="mypage-recent-empty"
          title="최근 본 상품이 없습니다"
          action={
            <Link to="/products" className="btn btn--primary">
              상품 보러 가기
            </Link>
          }
        />
      )}
      {products.length > 0 && (
        <div className="product-grid" data-testid="mypage-recent-list">
          {products.map((p) => (
            <div key={p.productId} className="recent-item" data-testid="mypage-recent-item" data-product-id={p.productId}>
              <ProductCard product={p} />
              <button
                type="button"
                className="recent-item__remove"
                aria-label={`${p.name} 기록 삭제`}
                onClick={() => removeRecentlyViewed(p.productId)}
                data-testid="mypage-recent-remove-btn"
              >
                ×
              </button>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
