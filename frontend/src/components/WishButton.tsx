import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router-dom';
import { wishlistApi } from '../api';
import { errorMessage } from '../api/client';
import { useAuth } from '../hooks/useAuth';
import { qk, useWishIds } from '../hooks/queries';
import { useToast } from '../hooks/useToast';

/**
 * 찜 하트 버튼 (WSH-001). 누를 때마다 추가 ↔ 해제. 비회원은 로그인 화면으로 보냈다가 돌아온다.
 * variant: card(상품 카드 이미지 위) · detail(상세, 찜 수 함께 표시)
 */
export function WishButton({ productId, wishCount, variant = 'card' }: { productId: number; wishCount?: number; variant?: 'card' | 'detail' }) {
  const { member } = useAuth();
  const wished = useWishIds().has(productId);
  const qc = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();

  const toggle = useMutation({
    mutationFn: () => (wished ? wishlistApi.remove(productId) : wishlistApi.add(productId)),
    onSuccess: (s) => {
      qc.setQueryData<number[]>(['wishlist', 'ids'], (ids = []) => (s.wished ? [...ids.filter((x) => x !== productId), productId] : ids.filter((x) => x !== productId)));
      qc.invalidateQueries({ queryKey: ['wishlist', 'list'] });
      qc.invalidateQueries({ queryKey: qk.product(productId) });
      if (variant === 'detail') toast(s.wished ? '찜한 상품에 담았어요.' : '찜을 해제했어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  if (member?.role === 'ADMIN') return null;

  const onClick = () => {
    if (!member) {
      navigate('/login', { state: { from: location } });
      return;
    }
    if (!toggle.isPending) toggle.mutate();
  };

  return (
    <button
      type="button"
      className={`wish-btn wish-btn--${variant} ${wished ? 'is-on' : ''}`}
      aria-pressed={wished}
      aria-label={wished ? '찜 해제' : '찜하기'}
      onClick={onClick}
      disabled={toggle.isPending}
      data-testid={variant === 'card' ? 'product-card-wish-btn' : 'product-wish-btn'}
    >
      <svg viewBox="0 0 24 24" width={variant === 'card' ? 20 : 22} height={variant === 'card' ? 20 : 22} aria-hidden="true">
        <path
          d="M12 20s-7-4.4-7-10a4 4 0 017-2.6A4 4 0 0119 10c0 5.6-7 10-7 10z"
          fill={wished ? 'currentColor' : 'none'}
          stroke="currentColor"
          strokeWidth="2"
          strokeLinejoin="round"
        />
      </svg>
      {variant === 'detail' && (
        <span className="wish-btn__count" data-testid="product-wish-count">
          {(wishCount ?? 0).toLocaleString()}
        </span>
      )}
    </button>
  );
}
