// U-004 장바구니
import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { cartApi } from '../../api';
import { qk, useCart } from '../../hooks/queries';
import { useToast } from '../../hooks/useToast';
import { ProductImage } from '../../components/ProductCard';
import { EmptyState, ErrorState, PageLoading, QuantityStepper } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { won } from '../../utils/format';
import { calcShippingFee, FREE_SHIPPING_THRESHOLD, MAX_CART_QTY } from '../../utils/rules';

export default function CartPage() {
  const { data: items, isLoading, isError, error, refetch } = useCart();
  const qc = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [initialized, setInitialized] = useState(false);

  // 처음 진입 시 주문 가능한 상품을 모두 선택
  useEffect(() => {
    if (items && !initialized) {
      setSelected(new Set(items.filter((i) => i.available).map((i) => i.cartItemId)));
      setInitialized(true);
    }
  }, [items, initialized]);

  // 주문 불가 상태가 된 상품은 선택에서 제외 (CRT-008)
  useEffect(() => {
    if (!items) return;
    setSelected((prev) => new Set([...prev].filter((id) => items.find((i) => i.cartItemId === id)?.available)));
  }, [items]);

  const invalidate = () => qc.invalidateQueries({ queryKey: qk.cart });
  const onError = (e: unknown) => toast(errorMessage(e), 'error');
  const updateQty = useMutation({ mutationFn: ({ id, qty }: { id: number; qty: number }) => cartApi.update(id, qty), onSuccess: invalidate, onError });
  const remove = useMutation({
    mutationFn: (ids: number[]) => cartApi.remove(ids),
    onSuccess: () => {
      invalidate();
      toast('삭제되었습니다.');
    },
    onError,
  });
  const clear = useMutation({ mutationFn: cartApi.clear, onSuccess: invalidate, onError });

  const available = useMemo(() => items?.filter((i) => i.available) ?? [], [items]);
  const chosen = available.filter((i) => selected.has(i.cartItemId));
  const itemsAmount = chosen.reduce((s, i) => s + i.unitPrice * i.quantity, 0);
  const shippingFee = calcShippingFee(itemsAmount);
  const allChecked = available.length > 0 && chosen.length === available.length;

  if (isLoading) return <PageLoading />;
  if (isError)
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      </div>
    );

  return (
    <div className="container">
      <div className="page-head">
        <h1>장바구니</h1>
      </div>

      {!items?.length ? (
        <EmptyState
          testId="cart-empty"
          title="장바구니가 비어 있습니다"
          description="마음에 드는 상품을 담아 보세요."
          action={
            <Link to="/products" className="btn btn--primary">
              쇼핑하러 가기
            </Link>
          }
        />
      ) : (
        <div className="two-col">
          <section aria-label="장바구니 상품">
            <div className="cart-toolbar">
              <label className="check">
                <input
                  type="checkbox"
                  checked={allChecked}
                  onChange={(e) => setSelected(e.target.checked ? new Set(available.map((i) => i.cartItemId)) : new Set())}
                  data-testid="cart-select-all-checkbox"
                />
                전체 선택 ({chosen.length}/{available.length})
              </label>
              <div className="cart-toolbar__actions">
                <button type="button" className="btn btn--secondary btn--xs" disabled={!selected.size || remove.isPending} onClick={() => remove.mutate([...selected])} data-testid="cart-delete-selected-btn">
                  선택 삭제
                </button>
                <button type="button" className="btn btn--secondary btn--xs" onClick={() => window.confirm('장바구니를 모두 비울까요?') && clear.mutate()} data-testid="cart-clear-btn">
                  전체 삭제
                </button>
              </div>
            </div>
            <ul className="cart-list">
              {items.map((it) => (
                <li key={it.cartItemId} className={`cart-item ${it.available ? '' : 'is-unavailable'}`} data-testid="cart-item" data-option-id={it.optionId}>
                  <input
                    type="checkbox"
                    aria-label={`${it.productName} 선택`}
                    checked={selected.has(it.cartItemId)}
                    disabled={!it.available}
                    onChange={(e) =>
                      setSelected((prev) => {
                        const next = new Set(prev);
                        if (e.target.checked) next.add(it.cartItemId);
                        else next.delete(it.cartItemId);
                        return next;
                      })
                    }
                    data-testid="cart-item-checkbox"
                  />
                  <Link to={`/products/${it.productId}`}>
                    <ProductImage productId={it.productId} categoryId={it.categoryId} color={it.color} artIndex={it.artIndex} brand={it.brand} name={it.productName} />
                  </Link>
                  <div className="cart-item__info">
                    <p className="cart-item__brand">{it.brand}</p>
                    <Link to={`/products/${it.productId}`} className="cart-item__name">
                      {it.productName}
                    </Link>
                    <p className="cart-item__option">{it.optionName}</p>
                    {it.unavailableReason && (
                      <span className="badge badge--error" data-testid="cart-item-unavailable">
                        {it.unavailableReason} · 주문 불가
                      </span>
                    )}
                  </div>
                  <div className="cart-item__side">
                    <QuantityStepper
                      value={it.quantity}
                      max={Math.max(1, Math.min(it.stock, MAX_CART_QTY))}
                      disabled={updateQty.isPending || it.stock <= 0 || it.unavailableReason === '판매 종료'}
                      onChange={(qty) => updateQty.mutate({ id: it.cartItemId, qty })}
                      testIdPrefix="cart-item-qty"
                    />
                    <span className="cart-item__price" data-testid="cart-item-price">
                      {won(it.unitPrice * it.quantity)}
                    </span>
                    <button type="button" className="link-btn" onClick={() => remove.mutate([it.cartItemId])} data-testid="cart-item-delete-btn">
                      삭제
                    </button>
                  </div>
                </li>
              ))}
            </ul>
          </section>

          <aside className="summary" aria-label="주문 금액">
            <h2>결제 예정 금액</h2>
            <dl>
              <div className="summary__row">
                <dt>상품 금액</dt>
                <dd data-testid="cart-items-amount">{won(itemsAmount)}</dd>
              </div>
              <div className="summary__row">
                <dt>배송비</dt>
                <dd data-testid="cart-shipping-fee">{shippingFee ? won(shippingFee) : '무료'}</dd>
              </div>
              <div className="summary__row summary__total">
                <dt>총 결제 예정 금액</dt>
                <dd data-testid="cart-total-amount">{won(itemsAmount + shippingFee)}</dd>
              </div>
            </dl>
            {itemsAmount > 0 && itemsAmount < FREE_SHIPPING_THRESHOLD && (
              <p className="summary__hint">{won(FREE_SHIPPING_THRESHOLD - itemsAmount)} 더 담으면 무료배송!</p>
            )}
            <button
              type="button"
              className="btn btn--primary btn--block"
              style={{ marginTop: 16 }}
              disabled={!chosen.length}
              onClick={() => navigate('/checkout', { state: { lines: chosen.map((i) => ({ optionId: i.optionId, quantity: i.quantity })), fromCart: true } })}
              data-testid="cart-order-btn"
            >
              {chosen.length ? `${chosen.length}개 상품 주문하기` : '주문할 상품을 선택하세요'}
            </button>
          </aside>
        </div>
      )}
    </div>
  );
}
