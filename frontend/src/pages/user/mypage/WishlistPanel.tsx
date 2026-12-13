// 마이페이지 "찜한 상품" (WSH-002) — 최신순, 품절 · 판매 종료 표시, 바로 장바구니 담기
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { cartApi, productApi, wishlistApi } from '../../../api';
import { errorMessage } from '../../../api/client';
import { qk } from '../../../hooks/queries';
import { useToast } from '../../../hooks/useToast';
import { ProductImage } from '../../../components/ProductCard';
import { EmptyState, ErrorState, PageLoading, Pagination } from '../../../components/ui';
import { formatDate, won } from '../../../utils/format';
import type { ProductSummary } from '../../../types';

export function WishlistPanel() {
  const [page, setPage] = useState(0);
  const qc = useQueryClient();
  const toast = useToast();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['wishlist', 'list', page], queryFn: () => wishlistApi.list(page) });

  const remove = useMutation({
    mutationFn: (productId: number) => wishlistApi.remove(productId),
    onSuccess: (s) => {
      qc.setQueryData<number[]>(['wishlist', 'ids'], (ids = []) => ids.filter((x) => x !== s.productId));
      qc.invalidateQueries({ queryKey: ['wishlist', 'list'] });
      toast('찜을 해제했어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  // 옵션이 하나뿐이면 바로 담고, 여러 개면 상세 화면에서 고르도록 안내한다
  const addToCart = useMutation({
    mutationFn: async (p: ProductSummary) => {
      const detail = await productApi.detail(p.productId);
      const inStock = detail.options.filter((o) => o.stock > 0);
      if (inStock.length !== 1 || detail.options.length !== 1) return { added: false as const, productId: p.productId };
      await cartApi.add(inStock[0].optionId, 1);
      return { added: true as const, productId: p.productId };
    },
    onSuccess: (r) => {
      if (r.added) {
        qc.invalidateQueries({ queryKey: qk.cart });
        toast('장바구니에 상품을 담았습니다.');
      } else {
        toast('옵션을 골라 주세요. 상품 상세로 이동해 주세요.', 'error');
      }
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <section aria-labelledby="wish-title">
      <h2 id="wish-title" className="panel-title">
        찜한 상품 {data && <span className="muted">{data.page.totalElements}개 · 최대 200개</span>}
      </h2>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data && data.content.length === 0 && (
        <EmptyState
          testId="mypage-wishlist-empty"
          title="찜한 상품이 없습니다"
          description="상품의 하트를 눌러 마음에 드는 상품을 모아 보세요."
          action={
            <Link to="/products" className="btn btn--primary btn--sm">
              상품 보러 가기
            </Link>
          }
        />
      )}
      {data && data.content.length > 0 && (
        <>
          <ul className="wish-list" data-testid="mypage-wishlist">
            {data.content.map(({ product: p, wishedAt }) => {
              const stopped = p.status === 'STOPPED';
              return (
                <li key={p.productId} className="wish-item" data-testid="mypage-wish-item" data-product-id={p.productId}>
                  <Link to={`/products/${p.productId}`} className="wish-item__img">
                    <ProductImage productId={p.productId} categoryId={p.categoryId} color={p.mainColor} artIndex={p.artIndex} brand={p.brand} name={p.name} />
                  </Link>
                  <div className="wish-item__body">
                    <p className="product-card__brand">{p.brand}</p>
                    <Link to={`/products/${p.productId}`} className="wish-item__name" data-testid="mypage-wish-name">
                      {p.name}
                    </Link>
                    <p className="wish-item__price">{won(p.price)}</p>
                    <p className="muted wish-item__date">{formatDate(wishedAt)} 찜</p>
                    {(stopped || p.soldOut) && (
                      <span className={`badge ${stopped ? 'badge--dark' : 'badge--gray'}`} data-testid="mypage-wish-status">
                        {stopped ? '판매 종료' : '품절'}
                      </span>
                    )}
                  </div>
                  <div className="wish-item__actions">
                    <button
                      type="button"
                      className="btn btn--secondary btn--xs"
                      disabled={stopped || p.soldOut || addToCart.isPending}
                      onClick={() => addToCart.mutate(p)}
                      data-testid="mypage-wish-cart-btn"
                    >
                      장바구니
                    </button>
                    <button type="button" className="link-btn" disabled={remove.isPending} onClick={() => remove.mutate(p.productId)} data-testid="mypage-wish-remove-btn">
                      삭제
                    </button>
                  </div>
                </li>
              );
            })}
          </ul>
          <Pagination page={data.page.number} totalPages={data.page.totalPages} onChange={setPage} testId="mypage-wishlist-pagination" />
        </>
      )}
    </section>
  );
}
