// A-004 주문 관리 — 주문 탭 · 클레임 탭(CLM-002)
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type BulkStatusResult } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, PageLoading, Pagination, StatusBadge } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDateTime, ORDER_STATUS_LABEL, seoulDateKey, won } from '../../utils/format';
import { ADMIN_TRANSITIONS } from '../../utils/orderRules';
import { ClaimsPanel } from './ClaimsPanel';
import type { Order, OrderStatus } from '../../types';

function OrderDrawer({ order }: { order: Order }) {
  const qc = useQueryClient();
  const toast = useToast();
  const next = ADMIN_TRANSITIONS[order.status] ?? [];
  const change = useMutation({
    mutationFn: (to: OrderStatus) => adminApi.changeOrderStatus(order.orderNo, to),
    onSuccess: (o) => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      qc.invalidateQueries({ queryKey: ['order', o.orderNo] });
      qc.invalidateQueries({ queryKey: ['orders'] });
      toast(`주문 상태를 '${ORDER_STATUS_LABEL[o.status]}'(으)로 변경했습니다.`);
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <aside className="card drawer" data-testid="admin-order-drawer">
      <h2>
        {order.orderNo} <StatusBadge status={order.status} />
      </h2>
      <table className="info-table" style={{ marginBottom: 16 }}>
        <tbody>
          <tr>
            <th>회원</th>
            <td>{order.memberLoginId}</td>
          </tr>
          <tr>
            <th>받는 분</th>
            <td>
              {order.receiverName} · {order.receiverPhone}
              <div className="muted">{order.shippingAddress}</div>
            </td>
          </tr>
          <tr>
            <th>운송장</th>
            <td>{order.trackingNo ?? '-'}</td>
          </tr>
          <tr>
            <th>결제 금액</th>
            <td>
              <strong>{won(order.totalAmount)}</strong> <span className="muted">(배송비 {won(order.shippingFee)})</span>
            </td>
          </tr>
        </tbody>
      </table>
      <ul className="order-lines" style={{ marginBottom: 16 }}>
        {order.items.map((it) => (
          <li key={it.orderItemId} style={{ fontSize: 14, padding: '6px 0', borderBottom: '1px solid var(--gray-100)' }}>
            {it.productName} <span className="muted">({it.optionName})</span> × {it.quantity} — {won(it.lineAmount)}
          </li>
        ))}
      </ul>

      <p className="field-label">상태 변경 (전이 가능한 다음 상태만 표시)</p>
      {next.length === 0 ? (
        <p className="muted">
          {order.status === 'CLAIM_REQUESTED' || order.status === 'RETURNING' ? (
            <>
              교환 · 반품 처리 중인 주문입니다. <Link to="/admin/orders?tab=claims">클레임 탭</Link>에서 처리해 주세요.
            </>
          ) : (
            '관리자가 변경할 수 있는 다음 상태가 없습니다.'
          )}
        </p>
      ) : (
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 16 }}>
          {next.map((to) => (
            <button
              key={to}
              type="button"
              className={`btn btn--sm ${to === 'REFUNDED' ? 'btn--danger' : 'btn--primary'}`}
              disabled={change.isPending}
              onClick={() => (to !== 'REFUNDED' || window.confirm('환불 처리하면 결제가 취소되고 재고가 복구됩니다. 진행할까요?')) && change.mutate(to)}
              data-testid={`admin-order-status-${to}-btn`}
            >
              {ORDER_STATUS_LABEL[to]}
            </button>
          ))}
        </div>
      )}

      <p className="field-label">상태 변경 이력</p>
      <ol className="timeline">
        {order.history.map((h, i) => (
          <li key={i}>
            <time>{formatDateTime(h.changedAt)}</time>
            <span>
              {h.fromStatus ? `${ORDER_STATUS_LABEL[h.fromStatus]} → ` : ''}
              <strong>{ORDER_STATUS_LABEL[h.toStatus]}</strong> <span className="muted">({h.changedBy})</span>
            </span>
          </li>
        ))}
      </ol>
    </aside>
  );
}

const BULK_TARGETS: OrderStatus[] = ['PREPARING', 'SHIPPING', 'DELIVERED'];

/** UX-101 일괄 변경 결과 요약 — 성공 N건, 실패 M건과 사유 */
function BulkResult({ result, onClose }: { result: BulkStatusResult; onClose: () => void }) {
  return (
    <div className={`bulk-result ${result.failed.length ? 'has-fail' : ''}`} role="status" data-testid="admin-bulk-result">
      <div className="bulk-result__head">
        <strong>
          {ORDER_STATUS_LABEL[result.status]} 일괄 변경 · 성공 <span data-testid="admin-bulk-success-count">{result.succeeded.length}</span>건, 실패{' '}
          <span data-testid="admin-bulk-fail-count">{result.failed.length}</span>건
        </strong>
        <button type="button" className="link-btn" onClick={onClose} aria-label="결과 닫기">
          닫기
        </button>
      </div>
      {result.failed.length > 0 && (
        <ul className="bulk-result__fails">
          {result.failed.map((f) => (
            <li key={f.orderNo} data-testid="admin-bulk-fail-item">
              <span className="nowrap">{f.orderNo}</span> — {f.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function OrdersPanel() {
  const [params] = useSearchParams();
  const today = seoulDateKey(new Date());
  const weekAgo = seoulDateKey(new Date(Date.now() - 6 * 86_400_000));
  const initialKeyword = params.get('keyword') ?? '';
  const [keyword, setKeyword] = useState(initialKeyword);
  const [query, setQuery] = useState({
    keyword: initialKeyword || undefined,
    from: initialKeyword ? undefined : weekAgo,
    to: initialKeyword ? undefined : today,
    status: (params.get('status') || undefined) as OrderStatus | undefined,
    page: 0,
  });
  const [selectedNo, setSelectedNo] = useState<string>();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'orders', query], queryFn: () => adminApi.orders(query), placeholderData: keepPreviousData });
  const selected = data?.content.find((o) => o.orderNo === selectedNo);
  const qc = useQueryClient();
  const toast = useToast();
  const [checked, setChecked] = useState<Set<string>>(new Set());
  const [bulkTo, setBulkTo] = useState<OrderStatus>('PREPARING');
  const [bulkResult, setBulkResult] = useState<BulkStatusResult>();
  const pageNos = data?.content.map((o) => o.orderNo) ?? [];
  const allChecked = pageNos.length > 0 && pageNos.every((n) => checked.has(n));
  const toggle = (no: string) =>
    setChecked((c) => {
      const next = new Set(c);
      if (next.has(no)) next.delete(no);
      else next.add(no);
      return next;
    });
  const bulk = useMutation({
    mutationFn: () => adminApi.changeOrderStatusBulk([...checked], bulkTo),
    onSuccess: (r) => {
      setBulkResult(r);
      setChecked(new Set(r.failed.map((f) => f.orderNo))); // 실패한 주문만 선택을 남긴다
      qc.invalidateQueries({ queryKey: ['admin', 'orders'] });
      qc.invalidateQueries({ queryKey: ['admin', 'dashboard'] });
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <div>
      <form
        className="toolbar-card"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery({ ...query, keyword: keyword || undefined, page: 0 });
        }}
      >
        <input type="search" aria-label="주문번호 또는 회원 아이디" placeholder="주문번호 또는 회원 아이디" value={keyword} onChange={(e) => setKeyword(e.target.value)} data-testid="admin-order-search-input" />
        <input type="date" aria-label="시작일" value={query.from ?? ''} onChange={(e) => setQuery({ ...query, from: e.target.value || undefined, page: 0 })} data-testid="admin-order-from-input" />
        <span aria-hidden="true">~</span>
        <input type="date" aria-label="종료일" value={query.to ?? ''} onChange={(e) => setQuery({ ...query, to: e.target.value || undefined, page: 0 })} data-testid="admin-order-to-input" />
        <select aria-label="주문 상태" value={query.status ?? ''} onChange={(e) => setQuery({ ...query, status: (e.target.value || undefined) as OrderStatus | undefined, page: 0 })} data-testid="admin-order-status-filter">
          <option value="">전체 상태</option>
          {Object.entries(ORDER_STATUS_LABEL).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
        <button type="submit" className="btn btn--primary btn--sm" data-testid="admin-order-search-btn">
          검색
        </button>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}건</span>
      </form>

      {checked.size > 0 && (
        <div className="bulk-bar" data-testid="admin-bulk-bar">
          <strong data-testid="admin-bulk-count">{checked.size}건 선택</strong>
          <select aria-label="일괄 변경할 상태" value={bulkTo} onChange={(e) => setBulkTo(e.target.value as OrderStatus)} data-testid="admin-bulk-status-select">
            {BULK_TARGETS.map((st) => (
              <option key={st} value={st}>
                {ORDER_STATUS_LABEL[st]}
              </option>
            ))}
          </select>
          <button type="button" className="btn btn--primary btn--sm" disabled={bulk.isPending} onClick={() => bulk.mutate()} data-testid="admin-bulk-apply-btn">
            {bulk.isPending ? '변경 중…' : '일괄 변경'}
          </button>
          <button type="button" className="link-btn" onClick={() => setChecked(new Set())}>
            선택 해제
          </button>
          <span className="muted">바꿀 수 없는 상태의 주문은 건너뜁니다.</span>
        </div>
      )}
      {bulkResult && <BulkResult result={bulkResult} onClose={() => setBulkResult(undefined)} />}

      <div className="split">
        <div>
          <div className="card" style={{ padding: 0 }}>
            {isLoading && <PageLoading />}
            {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
            {data?.content.length === 0 && <EmptyState title="조건에 맞는 주문이 없습니다" />}
            {!!data?.content.length && (
              <div className="table-wrap">
                <table className="table" data-testid="admin-order-table">
                  <thead>
                    <tr>
                      <th className="check-col">
                        <input
                          type="checkbox"
                          aria-label="이 페이지 주문 모두 선택"
                          checked={allChecked}
                          onChange={() =>
                            setChecked((c) => {
                              const next = new Set(c);
                              pageNos.forEach((n) => (allChecked ? next.delete(n) : next.add(n)));
                              return next;
                            })
                          }
                          data-testid="admin-order-check-all"
                        />
                      </th>
                      <th>주문번호</th>
                      <th>회원</th>
                      <th>상품</th>
                      <th className="num">금액</th>
                      <th>상태</th>
                      <th>주문일시</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.content.map((o) => (
                      <tr key={o.orderNo} className={`is-clickable ${selectedNo === o.orderNo ? 'is-selected' : ''}`} onClick={() => setSelectedNo(o.orderNo)} data-testid="admin-order-row" data-order-no={o.orderNo}>
                        <td className="check-col" onClick={(e) => e.stopPropagation()}>
                          <input type="checkbox" aria-label={`${o.orderNo} 선택`} checked={checked.has(o.orderNo)} onChange={() => toggle(o.orderNo)} data-testid="admin-order-check" />
                        </td>
                        <td className="nowrap">{o.orderNo}</td>
                        <td>{o.memberLoginId}</td>
                        <td className="muted">
                          {o.items[0].productName}
                          {o.items.length > 1 && ` 외 ${o.items.length - 1}`}
                        </td>
                        <td className="num">{won(o.totalAmount)}</td>
                        <td>
                          <StatusBadge status={o.status} />
                        </td>
                        <td className="muted nowrap">{formatDateTime(o.orderedAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
          {data && <Pagination page={data.page.number} totalPages={data.page.totalPages} onChange={(p) => setQuery({ ...query, page: p })} />}
        </div>
        {selected ? (
          <OrderDrawer key={selected.orderNo + selected.status} order={selected} />
        ) : (
          <aside className="card drawer">
            <p className="muted" style={{ margin: 0 }}>
              주문을 선택하면 상세 정보와 상태 변경 이력을 볼 수 있습니다.
            </p>
          </aside>
        )}
      </div>
    </div>
  );
}

export default function AdminOrdersPage() {
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') === 'claims' ? 'claims' : 'orders';
  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>주문 관리</h1>
          <p>{tab === 'orders' ? '기본 조회 기간은 최근 7일입니다.' : '교환 · 반품 신청을 승인 · 거절하고, 회수가 끝나면 완료 처리합니다.'}</p>
        </div>
      </div>
      <div className="seg" role="tablist" style={{ marginBottom: 16 }}>
        <button type="button" role="tab" aria-pressed={tab === 'orders'} onClick={() => setParams({})} data-testid="admin-orders-tab-orders">
          주문
        </button>
        <button type="button" role="tab" aria-pressed={tab === 'claims'} onClick={() => setParams({ tab: 'claims' })} data-testid="admin-orders-tab-claims">
          클레임 (교환 · 반품)
        </button>
      </div>
      {tab === 'orders' ? <OrdersPanel /> : <ClaimsPanel />}
    </div>
  );
}
