// UX-003 무료 배송까지 남은 금액 (BR-031) — 기준은 할인 전 상품 합계 (BR-005 · BR-013)
import { won } from '../utils/format';
import { FREE_SHIPPING_THRESHOLD } from '../utils/rules';

export function FreeShippingProgress({ itemsAmount, testIdPrefix }: { itemsAmount: number; testIdPrefix: 'cart' | 'checkout' }) {
  if (itemsAmount <= 0) return null;
  const left = Math.max(0, FREE_SHIPPING_THRESHOLD - itemsAmount);
  const percent = Math.min(100, Math.round((itemsAmount / FREE_SHIPPING_THRESHOLD) * 100));
  return (
    <div className={`free-ship${left === 0 ? ' free-ship--done' : ''}`}>
      <p className="free-ship__text" data-testid={`${testIdPrefix}-free-shipping-message`}>
        {left === 0 ? (
          <>무료 배송이 적용되었어요</>
        ) : (
          <>
            <strong>{won(left)}</strong> 더 담으면 무료 배송
          </>
        )}
      </p>
      <div
        className="free-ship__bar"
        role="progressbar"
        aria-label="무료 배송까지 진행률"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={percent}
        data-testid={`${testIdPrefix}-free-shipping-bar`}
      >
        <span style={{ width: `${percent}%` }} />
      </div>
    </div>
  );
}
