// A-004 주문 관리 · "클레임" 탭 (CLM-002 ~ CLM-004): 교환 · 반품 승인 · 거절 · 회수 완료
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api';
import { errorMessage } from '../../api/client';
import { useToast } from '../../hooks/useToast';
import { ClaimStatusChip } from '../../components/ClaimSection';
import { EmptyState, ErrorState, PageLoading, Pagination, StatusBadge } from '../../components/ui';
import { CLAIM_REASON_LABEL, CLAIM_STATUS_LABEL, CLAIM_TYPE_LABEL, formatDateTime, won } from '../../utils/format';
import type { Claim, ClaimStatus } from '../../types';

const FILTERS: { key: ClaimStatus | 'ALL'; label: string }[] = [
  { key: 'REQUESTED', label: '접수' },
  { key: 'APPROVED', label: '회수 중' },
  { key: 'COMPLETED', label: '완료' },
  { key: 'REJECTED', label: '거절' },
  { key: 'ALL', label: '전체' },
];

function ClaimDrawer({ claim }: { claim: Claim }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [rejecting, setRejecting] = useState(false);
  const [reason, setReason] = useState('');
  const process = useMutation({
    mutationFn: (action: 'APPROVE' | 'REJECT' | 'COMPLETE') => adminApi.processClaim(claim.claimId, action, action === 'REJECT' ? reason.trim() : undefined),
    onSuccess: (c, action) => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      toast(
        action === 'APPROVE'
          ? '승인했습니다. 상품 회수를 기다리는 중입니다.'
          : action === 'REJECT'
            ? '거절했습니다. 주문은 배송 완료 상태로 돌아갑니다.'
            : c.type === 'RETURN'
              ? `반품을 완료했습니다. 환불 금액 ${won(c.refundAmount ?? 0)}`
              : '교환 회수를 완료했습니다. 주문이 배송 준비로 바뀌었습니다.',
      );
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const typeLabel = CLAIM_TYPE_LABEL[claim.type];

  return (
    <aside className="card drawer" data-testid="admin-claim-drawer">
      <h2>
        {typeLabel} #{claim.claimId} <ClaimStatusChip claim={claim} />
      </h2>
      <table className="info-table" style={{ marginBottom: 16 }}>
        <tbody>
          <tr>
            <th>주문</th>
            <td>
              <Link to={`/admin/orders?keyword=${claim.orderNo}`}>{claim.orderNo}</Link> <StatusBadge status={claim.orderStatus} />
            </td>
          </tr>
          <tr>
            <th>회원</th>
            <td>{claim.memberLoginId}</td>
          </tr>
          <tr>
            <th>사유</th>
            <td>{CLAIM_REASON_LABEL[claim.reason]}</td>
          </tr>
          <tr>
            <th>내용</th>
            <td style={{ whiteSpace: 'pre-wrap' }}>{claim.content}</td>
          </tr>
          {claim.items.length > 0 && (
            <tr>
              <th>교환 옵션</th>
              <td>
                {claim.items.map((i) => (
                  <div key={i.orderItemId}>
                    {i.productName} × {i.quantity}: {i.oldOptionName} → <strong>{i.newOptionName}</strong>
                  </div>
                ))}
              </td>
            </tr>
          )}
          {claim.type === 'RETURN' && (
            <tr>
              <th>환불</th>
              <td data-testid="admin-claim-refund">
                결제 {won(claim.orderTotalAmount)} − 반품 배송비 {won(claim.returnFee)} ={' '}
                <strong>{won(claim.refundAmount ?? claim.orderTotalAmount - claim.returnFee)}</strong>
              </td>
            </tr>
          )}
          <tr>
            <th>신청</th>
            <td>{formatDateTime(claim.requestedAt)}</td>
          </tr>
          {claim.processedAt && (
            <tr>
              <th>처리</th>
              <td>
                {formatDateTime(claim.processedAt)} <span className="muted">({claim.processedBy})</span>
              </td>
            </tr>
          )}
          {claim.rejectReason && (
            <tr>
              <th>거절 사유</th>
              <td>{claim.rejectReason}</td>
            </tr>
          )}
        </tbody>
      </table>

      {claim.status === 'REQUESTED' && !rejecting && (
        <div style={{ display: 'flex', gap: 8 }}>
          <button type="button" className="btn btn--primary btn--sm" disabled={process.isPending} onClick={() => process.mutate('APPROVE')} data-testid="admin-claim-approve-btn">
            승인
          </button>
          <button type="button" className="btn btn--danger btn--sm" onClick={() => setRejecting(true)} data-testid="admin-claim-reject-btn">
            거절
          </button>
        </div>
      )}
      {claim.status === 'REQUESTED' && rejecting && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (reason.trim()) process.mutate('REJECT');
          }}
        >
          <label className="field-label" htmlFor="claim-reject-reason">
            거절 사유 (회원에게 보여요)
          </label>
          <textarea id="claim-reject-reason" className="input" rows={3} maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} data-testid="admin-claim-reject-reason" />
          <div style={{ display: 'flex', gap: 8, marginTop: 8 }}>
            <button type="submit" className="btn btn--danger btn--sm" disabled={!reason.trim() || process.isPending} data-testid="admin-claim-reject-submit-btn">
              거절 확정
            </button>
            <button type="button" className="btn btn--secondary btn--sm" onClick={() => setRejecting(false)}>
              취소
            </button>
          </div>
        </form>
      )}
      {claim.status === 'APPROVED' && (
        <button
          type="button"
          className="btn btn--primary btn--sm"
          disabled={process.isPending}
          onClick={() =>
            window.confirm(
              claim.type === 'RETURN'
                ? '회수 완료로 처리하면 결제가 취소되고 재고 · 쿠폰 · 적립금이 복구됩니다. 진행할까요?'
                : '회수 완료로 처리하면 새 옵션 재고를 차감하고 주문을 배송 준비로 되돌립니다. 진행할까요?',
            ) && process.mutate('COMPLETE')
          }
          data-testid="admin-claim-complete-btn"
        >
          {typeLabel} 회수 완료
        </button>
      )}
    </aside>
  );
}

export function ClaimsPanel() {
  const [status, setStatus] = useState<ClaimStatus | 'ALL'>('REQUESTED');
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState<number>();
  const query = { status: status === 'ALL' ? undefined : status, page };
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'claims', query],
    queryFn: () => adminApi.claims(query),
    placeholderData: keepPreviousData,
  });
  const selected = data?.content.find((c) => c.claimId === selectedId);

  return (
    <>
      <div className="seg" role="group" aria-label="클레임 상태" style={{ display: 'flex', width: 'fit-content', marginBottom: 16 }}>
        {FILTERS.map((f) => (
          <button
            key={f.key}
            type="button"
            aria-pressed={status === f.key}
            onClick={() => {
              setStatus(f.key);
              setPage(0);
            }}
            data-testid={`admin-claim-filter-${f.key}`}
          >
            {f.label}
          </button>
        ))}
      </div>
      <div className="split">
        <div>
          <div className="card" style={{ padding: 0 }}>
            {isLoading && <PageLoading />}
            {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
            {data?.content.length === 0 && <EmptyState title="교환 · 반품 신청이 없습니다" testId="admin-claim-empty" />}
            {!!data?.content.length && (
              <div className="table-wrap">
                <table className="table" data-testid="admin-claim-table">
                  <thead>
                    <tr>
                      <th>번호</th>
                      <th>주문번호</th>
                      <th>회원</th>
                      <th>유형</th>
                      <th>사유</th>
                      <th>상태</th>
                      <th>신청일시</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.content.map((c) => (
                      <tr
                        key={c.claimId}
                        className={`is-clickable ${selectedId === c.claimId ? 'is-selected' : ''}`}
                        onClick={() => setSelectedId(c.claimId)}
                        data-testid="admin-claim-row"
                        data-order-no={c.orderNo}
                      >
                        <td>{c.claimId}</td>
                        <td className="nowrap">{c.orderNo}</td>
                        <td>{c.memberLoginId}</td>
                        <td>{CLAIM_TYPE_LABEL[c.type]}</td>
                        <td className="muted">{CLAIM_REASON_LABEL[c.reason]}</td>
                        <td>{CLAIM_STATUS_LABEL[c.status]}</td>
                        <td className="muted nowrap">{formatDateTime(c.requestedAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
          {data && <Pagination page={data.page.number} totalPages={data.page.totalPages} onChange={setPage} />}
        </div>
        {selected ? (
          <ClaimDrawer key={selected.claimId + selected.status} claim={selected} />
        ) : (
          <aside className="card drawer">
            <p className="muted" style={{ margin: 0 }}>
              신청을 선택하면 내용을 확인하고 승인 · 거절 · 회수 완료를 처리할 수 있습니다.
            </p>
          </aside>
        )}
      </div>
    </>
  );
}
