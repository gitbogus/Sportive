// CLM-001 주문 상세 — 교환 · 반품 신청과 처리 현황 (BR-030)
import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { orderApi } from '../api';
import { errorMessage } from '../api/client';
import { useToast } from '../hooks/useToast';
import { CLAIM_REASON_LABEL, CLAIM_STATUS_LABEL, CLAIM_TYPE_LABEL, formatDateTime, isSellerFault, won } from '../utils/format';
import type { Claim, ClaimReason, ClaimType, ClaimView, Order } from '../types';
import { Modal } from './ui';

const REASONS = Object.keys(CLAIM_REASON_LABEL) as ClaimReason[];
const MAX_CONTENT = 500;

export function ClaimStatusChip({ claim }: { claim: Claim }) {
  return (
    <span className={`claim-status claim-status--${claim.status.toLowerCase()}`} data-testid="claim-status" data-status={claim.status}>
      {CLAIM_TYPE_LABEL[claim.type]} {CLAIM_STATUS_LABEL[claim.status]}
    </span>
  );
}

function ClaimModal({ order, view, onClose }: { order: Order; view: ClaimView; onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [type, setType] = useState<ClaimType>('RETURN');
  const [reason, setReason] = useState<ClaimReason>('SIZE');
  const [content, setContent] = useState('');
  const [error, setError] = useState('');
  const [options, setOptions] = useState<Record<number, number>>(() =>
    Object.fromEntries(view.items.map((it) => [it.orderItemId, it.optionId])),
  );
  const fee = type === 'RETURN' && !isSellerFault(reason) ? view.returnFee : 0;

  const submit = useMutation({
    mutationFn: () =>
      orderApi.requestClaim(order.orderNo, {
        type,
        reason,
        content: content.trim(),
        items: type === 'EXCHANGE' ? view.items.map((it) => ({ orderItemId: it.orderItemId, newOptionId: options[it.orderItemId] })) : undefined,
      }),
    onSuccess: (c) => {
      qc.invalidateQueries({ queryKey: ['order', order.orderNo] });
      qc.invalidateQueries({ queryKey: ['claim', order.orderNo] });
      qc.invalidateQueries({ queryKey: ['orders'] });
      toast(`${CLAIM_TYPE_LABEL[c.type]} 신청이 접수되었습니다. 처리 결과는 알림함으로 알려 드려요.`);
      onClose();
    },
    onError: (e) => setError(errorMessage(e)),
  });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!content.trim()) {
      setError('내용을 입력해 주세요.');
      return;
    }
    setError('');
    submit.mutate();
  };

  return (
    <Modal title="교환 · 반품 신청" onClose={onClose} testId="claim-modal" wide>
      <form onSubmit={onSubmit} noValidate>
        <p className="field-label">신청 유형</p>
        <div className="choice-row" role="radiogroup" aria-label="신청 유형">
          {(['RETURN', 'EXCHANGE'] as ClaimType[]).map((t) => (
            <label key={t}>
              <input type="radio" name="claim-type" checked={type === t} onChange={() => setType(t)} data-testid={`claim-type-${t}`} />
              {CLAIM_TYPE_LABEL[t]}
            </label>
          ))}
        </div>

        <label className="field-label" htmlFor="claim-reason">
          사유
        </label>
        <select id="claim-reason" className="input" value={reason} onChange={(e) => setReason(e.target.value as ClaimReason)} data-testid="claim-reason-select" style={{ marginBottom: 16 }}>
          {REASONS.map((r) => (
            <option key={r} value={r}>
              {CLAIM_REASON_LABEL[r]}
            </option>
          ))}
        </select>

        {type === 'EXCHANGE' && (
          <div style={{ marginBottom: 16 }}>
            <p className="field-label">교환할 옵션 (같은 가격의 옵션만 고를 수 있어요)</p>
            {view.items.map((it) => (
              <div key={it.orderItemId} style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 8, flexWrap: 'wrap' }}>
                <span style={{ flex: '1 1 200px' }}>
                  {it.productName} <span className="muted">({it.optionName} × {it.quantity})</span>
                </span>
                <select
                  className="input"
                  style={{ flex: '0 1 220px' }}
                  aria-label={`${it.productName} 교환 옵션`}
                  value={options[it.orderItemId]}
                  onChange={(e) => setOptions({ ...options, [it.orderItemId]: Number(e.target.value) })}
                  data-testid="claim-item-option-select"
                >
                  {it.options.map((o) => (
                    <option key={o.optionId} value={o.optionId} disabled={o.optionId !== it.optionId && o.stock < it.quantity}>
                      {o.name}
                      {o.optionId === it.optionId ? ' (같은 옵션)' : o.stock < it.quantity ? ' (품절)' : ''}
                    </option>
                  ))}
                </select>
              </div>
            ))}
          </div>
        )}

        <label className="field-label" htmlFor="claim-content">
          내용
        </label>
        <textarea
          id="claim-content"
          className="input"
          rows={4}
          maxLength={MAX_CONTENT}
          value={content}
          onChange={(e) => setContent(e.target.value)}
          placeholder="상품 상태와 신청 이유를 적어 주세요."
          data-testid="claim-content-input"
        />
        <p className="muted" style={{ textAlign: 'right', fontSize: 12, margin: '4px 0 12px' }}>
          {content.length} / {MAX_CONTENT}
        </p>

        {type === 'RETURN' ? (
          <p className="muted" data-testid="claim-expected-refund">
            예상 환불 금액 <strong>{won(order.totalAmount - fee)}</strong>
            {fee > 0 ? ` (결제 금액 ${won(order.totalAmount)} − 반품 배송비 ${won(fee)})` : ' (상품 불량 · 오배송은 반품 배송비 없음)'}
          </p>
        ) : (
          <p className="muted">교환은 배송비 없이 상품을 회수한 뒤 다시 보내 드립니다.</p>
        )}

        {error && (
          <p className="field__error" role="alert" data-testid="claim-error">
            {error}
          </p>
        )}
        <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', marginTop: 16 }}>
          <button type="button" className="btn btn--secondary" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary" disabled={submit.isPending} data-testid="claim-submit-btn">
            {submit.isPending ? '신청 중…' : `${CLAIM_TYPE_LABEL[type]} 신청`}
          </button>
        </div>
      </form>
    </Modal>
  );
}

const CLAIM_VISIBLE = ['DELIVERED', 'CLAIM_REQUESTED', 'RETURNING', 'PREPARING', 'SHIPPING', 'CONFIRMED', 'REFUNDED'];

export function ClaimSection({ order }: { order: Order }) {
  const [open, setOpen] = useState(false);
  const { data: view } = useQuery({
    queryKey: ['claim', order.orderNo, order.status],
    queryFn: () => orderApi.claim(order.orderNo),
    enabled: CLAIM_VISIBLE.includes(order.status),
  });
  if (!view) return null;
  const { claim } = view;

  if (!claim) {
    if (order.status !== 'DELIVERED') return null;
    return (
      <section className="claim-box" data-testid="order-detail-claim">
        <h2>교환 · 반품</h2>
        {view.canRequest ? (
          <>
            <p className="muted" style={{ marginTop: 0 }}>
              배송 완료 후 7일 이내, 구매 확정 전까지 신청할 수 있어요. 신청 마감:{' '}
              <strong data-testid="order-detail-claim-deadline">{view.deadline ? formatDateTime(view.deadline) : '-'}</strong>
              <br />
              신청 중에는 자동 구매 확정이 멈춥니다.
            </p>
            <button type="button" className="btn btn--secondary" onClick={() => setOpen(true)} data-testid="order-detail-claim-btn">
              교환/반품 신청
            </button>
          </>
        ) : (
          <p className="muted" style={{ margin: 0 }} data-testid="order-detail-claim-closed">
            교환 · 반품 신청 기간(배송 완료 후 7일)이 지났습니다.
          </p>
        )}
        {open && <ClaimModal order={order} view={view} onClose={() => setOpen(false)} />}
      </section>
    );
  }

  return (
    <section className="claim-box" data-testid="order-detail-claim">
      <h2>
        교환 · 반품 <ClaimStatusChip claim={claim} />
      </h2>
      <dl>
        <dt>신청 유형</dt>
        <dd>
          {CLAIM_TYPE_LABEL[claim.type]} · {CLAIM_REASON_LABEL[claim.reason]}
        </dd>
        <dt>신청일</dt>
        <dd>{formatDateTime(claim.requestedAt)}</dd>
        <dt>내용</dt>
        <dd style={{ whiteSpace: 'pre-wrap' }}>{claim.content}</dd>
        {claim.items.length > 0 && (
          <>
            <dt>교환 옵션</dt>
            <dd>
              {claim.items.map((i) => (
                <div key={i.orderItemId}>
                  {i.productName}: {i.oldOptionName} → <strong>{i.newOptionName}</strong>
                </div>
              ))}
            </dd>
          </>
        )}
        {claim.rejectReason && (
          <>
            <dt>거절 사유</dt>
            <dd data-testid="order-detail-claim-reject-reason">{claim.rejectReason}</dd>
          </>
        )}
        {claim.type === 'RETURN' && (
          <>
            <dt>반품 배송비</dt>
            <dd>{claim.returnFee > 0 ? won(claim.returnFee) : '없음'}</dd>
            <dt>환불 금액</dt>
            <dd data-testid="order-detail-claim-refund">
              {claim.refundAmount != null ? <strong>{won(claim.refundAmount)}</strong> : `${won(claim.orderTotalAmount - claim.returnFee)} (회수 완료 후 환불)`}
            </dd>
          </>
        )}
        {claim.processedAt && (
          <>
            <dt>처리일</dt>
            <dd>{formatDateTime(claim.processedAt)}</dd>
          </>
        )}
      </dl>
    </section>
  );
}
