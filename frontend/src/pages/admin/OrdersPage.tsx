// A-004 주문 관리
import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, PageLoading, Pagination, StatusBadge } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDateTime, ORDER_STATUS_LABEL, seoulDateKey, won } from '../../utils/format';
import { ADMIN_TRANSITIONS } from '../../utils/orderRules';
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
        <p className="muted">관리자가 변경할 수 있는 다음 상태가 없습니다.</p>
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

export default function AdminOrdersPage() {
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

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>주문 관리</h1>
          <p>기본 조회 기간은 최근 7일입니다.</p>
        </div>
      </div>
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
