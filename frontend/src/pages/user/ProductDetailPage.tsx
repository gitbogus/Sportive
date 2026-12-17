// U-003 상품 상세
import { useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { cartApi, productApi, restockApi } from '../../api';
import { qk, useCategoryLookup } from '../../hooks/queries';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import { ProductImage } from '../../components/ProductCard';
import { ProductArt } from '../../components/ProductArt';
import { WishButton } from '../../components/WishButton';
import { EmptyState, ErrorState, NotFoundView, PageLoading, QuantityStepper, Stars } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { formatDate, won } from '../../utils/format';
import { addRecentlyViewed } from '../../utils/recentlyViewed';
import { FREE_SHIPPING_THRESHOLD, LOW_STOCK_THRESHOLD, MAX_CART_QTY } from '../../utils/rules';

/** RST-001: 품절 옵션을 고르면 재입고 알림 신청 / 신청 취소 */
function RestockBox({ productId, optionId, label }: { productId: number; optionId: number; label: string }) {
  const { member } = useAuth();
  const qc = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const isUser = member?.role === 'USER';
  const { data: mine = [] } = useQuery({ queryKey: ['restock', productId], queryFn: () => restockApi.mine(productId), enabled: isUser });
  const request = mine.find((r) => r.optionId === optionId);
  const refresh = () => qc.invalidateQueries({ queryKey: ['restock', productId] });
  const apply = useMutation({
    mutationFn: () => restockApi.request(optionId),
    onSuccess: () => {
      refresh();
      toast('재입고 알림을 신청했어요. 입고되면 알림함으로 알려드릴게요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const cancel = useMutation({
    mutationFn: () => restockApi.cancel(request!.requestId),
    onSuccess: () => {
      refresh();
      toast('재입고 알림 신청을 취소했어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  if (member?.role === 'ADMIN') return null;
  return (
    <div className="restock-box" data-testid="product-detail-restock">
      <p>
        <strong>{label}</strong> 옵션은 품절이에요. 다시 입고되면 알림함으로 알려드릴게요.
      </p>
      {request ? (
        <button type="button" className="btn btn--secondary btn--sm" disabled={cancel.isPending} onClick={() => cancel.mutate()} data-testid="product-detail-restock-cancel-btn">
          알림 신청됨 · 취소
        </button>
      ) : (
        <button
          type="button"
          className="btn btn--primary btn--sm"
          disabled={apply.isPending}
          onClick={() => (isUser ? apply.mutate() : navigate('/login', { state: { from: location } }))}
          data-testid="product-detail-restock-btn"
        >
          재입고 알림 신청
        </button>
      )}
    </div>
  );
}

function Reviews({ productId }: { productId: number }) {
  const [sort, setSort] = useState<'latest' | 'rating'>('latest');
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: qk.reviews(productId, sort), queryFn: () => productApi.reviews(productId, sort) });
  if (isLoading) return <PageLoading />;
  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;
  if (!data) return null;
  const max = Math.max(1, ...data.distribution.map((d) => d.count));
  return (
    <div data-testid="product-detail-reviews">
      <div className="review-summary">
        <div className="review-summary__score">
          <strong data-testid="product-detail-review-avg">{data.avgRating.toFixed(1)}</strong>
          <Stars rating={data.avgRating} size="lg" />
          <p className="muted" style={{ margin: '8px 0 0', fontSize: 13 }}>
            리뷰 {data.reviewCount.toLocaleString()}개
          </p>
        </div>
        <div aria-label="평점 분포">
          {data.distribution.map((d) => (
            <div key={d.score} className="dist-row">
              <span>{d.score}점</span>
              <span className="dist-bar">
                <span style={{ width: `${(d.count / max) * 100}%` }} />
              </span>
              <span className="muted">{d.count}</span>
            </div>
          ))}
        </div>
      </div>
      <div className="sort-tabs" role="group" aria-label="리뷰 정렬" style={{ marginBottom: 8 }}>
        <button type="button" aria-pressed={sort === 'latest'} onClick={() => setSort('latest')}>
          최신순
        </button>
        <button type="button" aria-pressed={sort === 'rating'} onClick={() => setSort('rating')}>
          평점순
        </button>
      </div>
      {data.content.length === 0 ? (
        <EmptyState title="아직 작성된 리뷰가 없습니다" description="구매 확정 후 첫 리뷰를 남겨 주세요." />
      ) : (
        <ul className="review-list">
          {data.content.map((r) => (
            <li key={r.reviewId} className="review-item" data-testid="review-item">
              <div className="review-item__meta">
                <Stars rating={r.rating} />
                <span>{r.memberLoginId}</span>
                <span>{formatDate(r.createdAt)}</span>
              </div>
              {/* React가 텍스트를 이스케이프하므로 스크립트가 실행되지 않는다 (TC-118) */}
              <p data-testid="review-content">{r.content}</p>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export default function ProductDetailPage() {
  const { id } = useParams();
  const productId = Number(id);
  const { member } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const qc = useQueryClient();
  const categoryLookup = useCategoryLookup();

  const { data: product, isLoading, isError, error, refetch } = useQuery({
    queryKey: qk.product(productId),
    queryFn: () => productApi.detail(productId),
    enabled: Number.isInteger(productId) && productId > 0,
  });

  const [color, setColor] = useState<string>();
  const [size, setSize] = useState<string>();
  const [qty, setQty] = useState(1);
  const [optionError, setOptionError] = useState('');
  const [tab, setTab] = useState<'detail' | 'reviews'>('detail');
  const [view, setView] = useState(0);

  const colors = useMemo(() => [...new Set(product?.options.map((o) => o.color))], [product]);
  const sizes = useMemo(() => [...new Set(product?.options.map((o) => o.size))], [product]);

  // 다른 상품으로 이동하면 이전 상품에서 고른 옵션·이미지 보기를 초기화한다 (아래 단일 옵션 자동 선택보다 먼저 실행)
  useEffect(() => {
    setColor(undefined);
    setSize(undefined);
    setQty(1);
    setOptionError('');
    setView(0);
  }, [productId]);

  // RCV-001: 상품을 불러오면 최근 본 상품에 기록한다 (판매 종료 상품은 표시할 때 빠진다)
  const loadedId = product?.productId;
  useEffect(() => {
    if (loadedId) addRecentlyViewed(loadedId);
  }, [loadedId]);

  useEffect(() => {
    if (colors.length === 1) setColor(colors[0]);
    if (sizes.length === 1) setSize(sizes[0]);
  }, [colors, sizes]);

  const selected = product?.options.find((o) => o.color === color && o.size === size);
  const maxQty = Math.max(1, Math.min(selected?.stock ?? 1, MAX_CART_QTY));
  useEffect(() => {
    setQty((q) => Math.min(q, maxQty));
  }, [maxQty]);

  const addToCart = useMutation({
    mutationFn: () => cartApi.add(selected!.optionId, qty),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: qk.cart });
      toast('장바구니에 상품을 담았습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  if (!Number.isInteger(productId) || productId <= 0 || (isError && isApiError(error) && error.status === 404)) return <NotFoundView />;
  if (isLoading) return <PageLoading />;
  if (isError || !product) {
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      </div>
    );
  }

  // 고른 색상이 있으면 그 색으로 이미지를 보여 준다
  const artColor = color && colors.includes(color) ? color : product.mainColor;
  const stopped = product.status === 'STOPPED';
  const blocked = stopped || product.soldOut;
  const cat = categoryLookup.find(product.categoryId);
  const parent = categoryLookup.find(cat?.parentId);

  const ensureReady = () => {
    if (!member) {
      navigate('/login', { state: { from: location } });
      return false;
    }
    if (!selected) {
      setOptionError(colors.length > 1 && !color ? '색상을 선택해 주세요.' : '사이즈를 선택해 주세요.');
      return false;
    }
    if (selected.stock <= 0) {
      setOptionError('품절된 옵션입니다.');
      return false;
    }
    setOptionError('');
    return true;
  };

  const isOptionSoldOut = (c?: string, s?: string) =>
    product.options.filter((o) => (!c || o.color === c) && (!s || o.size === s)).every((o) => o.stock <= 0);

  return (
    <div className="container">
      <nav className="breadcrumb" aria-label="현재 위치" style={{ paddingTop: 24 }}>
        <Link to="/">홈</Link>
        {parent && (
          <>
            <span aria-hidden="true">›</span>
            <Link to={`/products?category=${parent.categoryId}`}>{parent.name}</Link>
          </>
        )}
        {cat && (
          <>
            <span aria-hidden="true">›</span>
            <Link to={`/products?category=${cat.categoryId}`}>{cat.name}</Link>
          </>
        )}
      </nav>

      <div className="detail" data-testid="product-detail" data-product-id={product.productId}>
        <div className="detail__gallery">
          <ProductImage productId={product.productId} categoryId={product.categoryId} color={artColor} artIndex={product.artIndex} brand={product.brand} view={view} name={product.name} />
          <div className="detail__thumbs" role="group" aria-label="이미지 보기 선택">
            {[0, 1, 2, 3].map((i) => (
              <button key={i} type="button" className="detail__thumb" aria-pressed={view === i} aria-label={`${i + 1}번 이미지 보기`} onClick={() => setView(i)}>
                <ProductArt productId={product.productId} categoryId={product.categoryId} color={artColor} artIndex={product.artIndex} brand={product.brand} view={i} />
              </button>
            ))}
          </div>
        </div>

        <div className="detail__info">
          <p className="detail__brand" data-testid="product-detail-brand">
            {product.brand}
          </p>
          <div className="detail__title-row">
            <h1 className="detail__name" data-testid="product-detail-name">
              {product.name}
            </h1>
            <WishButton productId={product.productId} wishCount={product.wishCount} variant="detail" />
          </div>
          <div className="detail__rating">
            <Stars rating={product.avgRating} />
            <span>
              {product.avgRating.toFixed(1)} · 리뷰 {product.reviewCount.toLocaleString()}
            </span>
          </div>
          <p className="detail__price" data-testid="product-detail-price">
            {won(product.price)}
          </p>
          <p className="detail__ship">
            배송비 3,000원 · {won(FREE_SHIPPING_THRESHOLD)} 이상 구매 시 무료배송 · 상품 코드 {product.productCode}
          </p>

          {stopped && (
            <div className="notice-box notice-box--error" data-testid="product-detail-stopped">
              판매가 종료된 상품입니다.
            </div>
          )}
          {!stopped && product.soldOut && (
            <div className="notice-box notice-box--error" data-testid="product-detail-soldout">
              모든 옵션이 품절되었습니다.
            </div>
          )}

          {!stopped && (
            <>
              <div className="option-group">
                <p className="option-group__label">
                  색상 <span>{color ?? '선택해 주세요'}</span>
                </p>
                <div className="option-chips" role="group" aria-label="색상 선택">
                  {colors.map((c) => (
                    <button key={c} type="button" className={`chip ${isOptionSoldOut(c) ? 'is-soldout' : ''}`} aria-pressed={color === c} onClick={() => setColor(c)} data-testid={`product-detail-color-${c}`}>
                      {c}
                    </button>
                  ))}
                </div>
              </div>
              <div className="option-group">
                <p className="option-group__label">
                  사이즈 <span>{size ?? '선택해 주세요'}</span>
                </p>
                <div className="option-chips" role="group" aria-label="사이즈 선택">
                  {sizes.map((s) => {
                    const exists = product.options.some((o) => o.size === s && (!color || o.color === color));
                    return (
                      <button
                        key={s}
                        type="button"
                        className={`chip ${exists && isOptionSoldOut(color, s) ? 'is-soldout' : ''}`}
                        aria-pressed={size === s}
                        disabled={!exists}
                        onClick={() => {
                          setSize(s);
                          setOptionError('');
                        }}
                        data-testid={`product-detail-size-${s}`}
                      >
                        {s}
                      </button>
                    );
                  })}
                </div>
                {selected && (
                  <p className={`stock-note ${selected.stock <= LOW_STOCK_THRESHOLD ? 'is-low' : ''}`} data-testid="product-detail-stock">
                    {selected.stock <= 0 ? '품절' : selected.stock <= LOW_STOCK_THRESHOLD ? `품절 임박 · ${selected.stock}개 남음` : `재고 ${selected.stock}개`}
                  </p>
                )}
                {selected && selected.stock <= 0 && (
                  <RestockBox productId={product.productId} optionId={selected.optionId} label={`${selected.color} / ${selected.size}`} />
                )}
                {optionError && (
                  <p className="form-error" role="alert" data-testid="product-detail-option-error">
                    {optionError}
                  </p>
                )}
              </div>

              <div className="qty-row">
                <span style={{ fontWeight: 700 }}>수량</span>
                <QuantityStepper value={qty} max={maxQty} onChange={setQty} disabled={!selected || selected.stock <= 0} testIdPrefix="product-detail-qty" />
              </div>
              <div className="total-row">
                <span>총 상품 금액</span>
                <strong data-testid="product-detail-total">{won(product.price * qty)}</strong>
              </div>
            </>
          )}

          <div className="detail__actions">
            <button type="button" className="btn btn--secondary" disabled={blocked || addToCart.isPending} onClick={() => ensureReady() && addToCart.mutate()} data-testid="product-detail-add-to-cart-btn">
              {addToCart.isPending ? '담는 중…' : '장바구니'}
            </button>
            <button
              type="button"
              className="btn btn--primary"
              disabled={blocked}
              onClick={() => ensureReady() && navigate('/checkout', { state: { lines: [{ optionId: selected!.optionId, quantity: qty }], fromCart: false } })}
              data-testid="product-detail-buy-now-btn"
            >
              {stopped ? '판매 종료' : product.soldOut ? '품절' : '바로 구매'}
            </button>
          </div>
        </div>
      </div>

      <div className="tabs" role="tablist">
        <button type="button" role="tab" aria-selected={tab === 'detail'} onClick={() => setTab('detail')}>
          상세 정보
        </button>
        <button type="button" role="tab" aria-selected={tab === 'reviews'} onClick={() => setTab('reviews')} data-testid="product-detail-reviews-tab">
          리뷰 ({product.reviewCount.toLocaleString()})
        </button>
      </div>
      <div role="tabpanel">{tab === 'detail' ? <p className="description">{product.description}</p> : <Reviews productId={product.productId} />}</div>
    </div>
  );
}
