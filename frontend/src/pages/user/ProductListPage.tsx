// U-002 상품 목록 — 필터·정렬·페이지 상태를 URL 쿼리에 반영한다.
import { type FormEvent, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { productApi } from '../../api';
import { qk, useBrands, useCategories, useCategoryLookup } from '../../hooks/queries';
import { ProductCard } from '../../components/ProductCard';
import { EmptyState, ErrorState, Pagination, SkeletonGrid } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import type { ProductQuery, SortKey } from '../../types';

const SORTS: { key: SortKey; label: string }[] = [
  { key: 'latest', label: '최신순' },
  { key: 'popular', label: '인기순' },
  { key: 'priceAsc', label: '가격 낮은순' },
  { key: 'priceDesc', label: '가격 높은순' },
];

const num = (v: string | null) => (v && /^\d+$/.test(v) ? Number(v) : undefined);

export default function ProductListPage() {
  const [params, setParams] = useSearchParams();
  const { data: categories } = useCategories();
  const { data: brands } = useBrands();
  const categoryLookup = useCategoryLookup();
  const [filtersOpen, setFiltersOpen] = useState(false);

  const query: ProductQuery = {
    categoryId: num(params.get('category')),
    q: params.get('q') ?? undefined,
    minPrice: num(params.get('minPrice')),
    maxPrice: num(params.get('maxPrice')),
    brands: params.get('brand')?.split(',').filter(Boolean),
    excludeSoldOut: params.get('excludeSoldOut') === 'true',
    sort: (params.get('sort') as SortKey) || 'latest',
    page: Math.max(0, (num(params.get('page')) ?? 1) - 1),
    size: 20,
  };

  const [minPrice, setMinPrice] = useState(params.get('minPrice') ?? '');
  const [maxPrice, setMaxPrice] = useState(params.get('maxPrice') ?? '');
  const [priceError, setPriceError] = useState('');
  useEffect(() => {
    setMinPrice(params.get('minPrice') ?? '');
    setMaxPrice(params.get('maxPrice') ?? '');
  }, [params]);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: qk.products(query),
    queryFn: () => productApi.list(query),
    placeholderData: keepPreviousData,
  });

  const update = (patch: Record<string, string | undefined>, resetPage = true) => {
    const next = new URLSearchParams(params);
    Object.entries(patch).forEach(([k, v]) => (v ? next.set(k, v) : next.delete(k)));
    if (resetPage) next.delete('page');
    setParams(next);
  };

  const applyPrice = (e: FormEvent) => {
    e.preventDefault();
    const min = minPrice ? Number(minPrice) : undefined;
    const max = maxPrice ? Number(maxPrice) : undefined;
    if (min != null && max != null && min > max) {
      setPriceError('최소 가격이 최대 가격보다 클 수 없습니다.');
      return;
    }
    setPriceError('');
    update({ minPrice: min != null ? String(min) : undefined, maxPrice: max != null ? String(max) : undefined });
  };

  const toggleBrand = (b: string) => {
    const set = new Set(query.brands ?? []);
    if (set.has(b)) set.delete(b);
    else set.add(b);
    update({ brand: [...set].join(',') || undefined });
  };

  const cat = categoryLookup.find(query.categoryId);
  const parent = categoryLookup.find(cat?.parentId);
  const title = query.q ? `'${query.q}' 검색 결과` : cat?.name ?? (query.sort === 'popular' ? 'BEST' : '전체 상품');
  const hasFilter = !!(query.minPrice || query.maxPrice || query.brands?.length || query.excludeSoldOut);

  return (
    <div className="container">
      <div className="page-head">
        <nav className="breadcrumb" aria-label="현재 위치" data-testid="product-list-breadcrumb">
          <Link to="/">홈</Link>
          <span aria-hidden="true">›</span>
          <Link to="/products">전체 상품</Link>
          {parent && (
            <>
              <span aria-hidden="true">›</span>
              <Link to={`/products?category=${parent.categoryId}`}>{parent.name}</Link>
            </>
          )}
          {cat && (
            <>
              <span aria-hidden="true">›</span>
              <span aria-current="page">{cat.name}</span>
            </>
          )}
        </nav>
        <h1 data-testid="product-list-title">{title}</h1>
      </div>

      <div className="list-layout">
        <aside className={`filters ${filtersOpen ? 'is-open' : ''}`} aria-label="검색 필터">
          <div className="filter-group">
            <h2>카테고리</h2>
            <ul className="filter-cats">
              <li>
                <button type="button" className={!query.categoryId ? 'is-active' : ''} onClick={() => update({ category: undefined })}>
                  전체
                </button>
              </li>
              {categories?.map((c) => (
                <li key={c.categoryId}>
                  <button type="button" className={query.categoryId === c.categoryId ? 'is-active' : ''} onClick={() => update({ category: String(c.categoryId) })} data-testid={`filter-category-${c.categoryId}`}>
                    {c.name}
                  </button>
                  {(query.categoryId === c.categoryId || cat?.parentId === c.categoryId) && (
                    <ul>
                      {c.children?.map((s) => (
                        <li key={s.categoryId}>
                          <button type="button" className={query.categoryId === s.categoryId ? 'is-active' : ''} onClick={() => update({ category: String(s.categoryId) })}>
                            {s.name}
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </li>
              ))}
            </ul>
          </div>

          <form className="filter-group" onSubmit={applyPrice} noValidate>
            <h2>가격</h2>
            <div className="price-inputs">
              <label className="sr-only" htmlFor="min-price">
                최소 가격
              </label>
              <input id="min-price" inputMode="numeric" placeholder="최소" value={minPrice} onChange={(e) => setMinPrice(e.target.value.replace(/\D/g, ''))} data-testid="filter-min-price-input" />
              <span aria-hidden="true">~</span>
              <label className="sr-only" htmlFor="max-price">
                최대 가격
              </label>
              <input id="max-price" inputMode="numeric" placeholder="최대" value={maxPrice} onChange={(e) => setMaxPrice(e.target.value.replace(/\D/g, ''))} data-testid="filter-max-price-input" />
            </div>
            {priceError && (
              <p className="form-error" role="alert" data-testid="filter-price-error">
                {priceError}
              </p>
            )}
            <button type="submit" className="btn btn--secondary btn--sm btn--block" style={{ marginTop: 10 }} data-testid="filter-price-apply-btn">
              가격 적용
            </button>
          </form>

          <div className="filter-group">
            <h2>브랜드</h2>
            {brands?.map((b) => (
              <label key={b} className="check">
                <input type="checkbox" checked={query.brands?.includes(b) ?? false} onChange={() => toggleBrand(b)} data-testid={`filter-brand-${b}`} />
                {b}
              </label>
            ))}
          </div>

          <div className="filter-group">
            <h2>옵션</h2>
            <label className="check">
              <input type="checkbox" checked={!!query.excludeSoldOut} onChange={(e) => update({ excludeSoldOut: e.target.checked ? 'true' : undefined })} data-testid="filter-exclude-soldout" />
              품절 상품 제외
            </label>
          </div>

          {hasFilter && (
            <button type="button" className="link-btn" onClick={() => update({ minPrice: undefined, maxPrice: undefined, brand: undefined, excludeSoldOut: undefined })}>
              필터 초기화
            </button>
          )}
        </aside>

        <section aria-label="상품 목록">
          <div className="list-toolbar">
            <p className="list-toolbar__count" data-testid="product-list-total">
              총 <strong>{(data?.page.totalElements ?? 0).toLocaleString()}</strong>개 {isFetching && !isLoading && '· 업데이트 중…'}
            </p>
            <div className="list-toolbar__actions" style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
              <button type="button" className="btn btn--secondary btn--xs filter-toggle" aria-expanded={filtersOpen} onClick={() => setFiltersOpen((v) => !v)}>
                필터 {filtersOpen ? '닫기' : '열기'}
              </button>
              <div className="sort-tabs" role="group" aria-label="정렬">
                {SORTS.map((s) => (
                  <button key={s.key} type="button" aria-pressed={query.sort === s.key} onClick={() => update({ sort: s.key })} data-testid={`sort-${s.key}`}>
                    {s.label}
                  </button>
                ))}
              </div>
            </div>
          </div>

          {isLoading && <SkeletonGrid count={8} />}
          {isError &&
            (isApiError(error) && error.code === 'VALIDATION_ERROR' ? (
              <EmptyState testId="product-list-validation" title={error.message} description="검색 조건을 확인해 주세요." />
            ) : (
              <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
            ))}
          {data && data.content.length === 0 && (
            <EmptyState
              testId="product-list-empty"
              title="검색 결과가 없습니다"
              description="검색어나 필터 조건을 바꿔 다시 찾아보세요."
              action={
                <Link to="/products" className="btn btn--primary btn--sm">
                  전체 상품 보기
                </Link>
              }
            />
          )}
          {data && data.content.length > 0 && (
            <>
              <div className="product-grid" data-testid="product-list-grid">
                {data.content.map((p) => (
                  <ProductCard key={p.productId} product={p} />
                ))}
              </div>
              <Pagination
                page={data.page.number}
                totalPages={data.page.totalPages}
                onChange={(p) => {
                  update({ page: p > 0 ? String(p + 1) : undefined }, false);
                  window.scrollTo({ top: 0 });
                }}
              />
            </>
          )}
        </section>
      </div>
    </div>
  );
}
