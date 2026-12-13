// A-003 재고 관리
import { type FormEvent, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type InventoryRow } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, PageLoading, Pagination } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDateTime } from '../../utils/format';
import { LOW_STOCK_THRESHOLD } from '../../utils/rules';

const TYPE_LABEL = { IN: '입고', ORDER: '차감(주문)', CANCEL: '복구(취소)', ADJUST: '수동 조정' } as const;

function InventoryDrawer({ row, onDone }: { row: InventoryRow; onDone: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [qty, setQty] = useState(String(row.stock));
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const history = useQuery({ queryKey: ['admin', 'inventory-history', row.optionId], queryFn: () => adminApi.inventoryHistory(row.optionId) });

  const adjust = useMutation({
    mutationFn: () => adminApi.adjustInventory(row.optionId, Number(qty), reason),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      qc.invalidateQueries({ queryKey: ['product', row.productId] });
      toast('재고가 변경되었습니다.');
      setReason('');
      onDone();
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const errs = Object.fromEntries(
      Object.entries({
        qty: /^\d+$/.test(qty) ? '' : '0 이상의 정수를 입력해 주세요.',
        reason: reason.trim() ? '' : '변경 사유를 입력해 주세요.',
      }).filter(([, v]) => v),
    );
    setErrors(errs);
    if (!Object.keys(errs).length) adjust.mutate();
  };

  return (
    <aside className="card drawer" data-testid="admin-inventory-drawer">
      <h2>재고 수정</h2>
      <p style={{ margin: '0 0 4px', fontWeight: 700 }}>{row.productName}</p>
      <p className="muted" style={{ margin: '0 0 16px', fontSize: 13 }}>
        {row.color} / {row.size} · 현재 {row.stock}개
      </p>
      <form onSubmit={submit} noValidate>
        <Field label="변경 후 수량" inputMode="numeric" value={qty} onChange={(e) => setQty(e.target.value.replace(/[^\d]/g, ''))} error={errors.qty} testId="admin-inventory-qty-input" />
        <Field label="변경 사유" placeholder="예: 입고, 실사 조정" value={reason} onChange={(e) => setReason(e.target.value)} error={errors.reason} testId="admin-inventory-reason-input" />
        <button type="submit" className="btn btn--primary btn--sm btn--block" disabled={adjust.isPending} data-testid="admin-inventory-save-btn">
          저장
        </button>
      </form>
      <h2 style={{ marginTop: 24 }}>재고 이력</h2>
      {history.isLoading && <PageLoading />}
      {history.data?.length === 0 && <p className="muted">이력이 없습니다.</p>}
      {!!history.data?.length && (
        <table className="table" data-testid="admin-inventory-history">
          <thead>
            <tr>
              <th>일시</th>
              <th>구분</th>
              <th className="num">변동</th>
              <th className="num">결과</th>
            </tr>
          </thead>
          <tbody>
            {history.data.map((h) => (
              <tr key={h.historyId}>
                <td className="muted nowrap">{formatDateTime(h.createdAt)}</td>
                <td>
                  {TYPE_LABEL[h.type]}
                  <div className="muted">{h.reason ?? h.orderNo}</div>
                </td>
                <td className={`num ${h.changeQty < 0 ? 'text-error' : 'text-success'}`}>{h.changeQty > 0 ? `+${h.changeQty}` : h.changeQty}</td>
                <td className="num">{h.afterQty}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </aside>
  );
}

export default function AdminInventoryPage() {
  const [params] = useSearchParams();
  const [keyword, setKeyword] = useState('');
  const [query, setQuery] = useState({ q: undefined as string | undefined, lowOnly: params.get('low') === '1', page: 0 });
  const [selected, setSelected] = useState<InventoryRow>();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'inventory', query], queryFn: () => adminApi.inventory(query), placeholderData: keepPreviousData });

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>재고 관리</h1>
          <p>옵션(사이즈·색상)별 재고 · {LOW_STOCK_THRESHOLD}개 이하는 재고 부족</p>
        </div>
      </div>
      <form
        className="toolbar-card"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery({ ...query, q: keyword || undefined, page: 0 });
        }}
      >
        <input type="search" aria-label="상품 검색" placeholder="상품명 또는 상품 코드" value={keyword} onChange={(e) => setKeyword(e.target.value)} data-testid="admin-inventory-search-input" />
        <button type="submit" className="btn btn--primary btn--sm">
          검색
        </button>
        <label className="check">
          <input type="checkbox" checked={query.lowOnly} onChange={(e) => setQuery({ ...query, lowOnly: e.target.checked, page: 0 })} data-testid="admin-inventory-low-only" />
          재고 부족만 보기
        </label>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}개 옵션</span>
      </form>

      <div className="split">
        <div>
          <div className="card" style={{ padding: 0 }}>
            {isLoading && <PageLoading />}
            {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
            {data?.content.length === 0 && <EmptyState title="조건에 맞는 옵션이 없습니다" />}
            {!!data?.content.length && (
              <div className="table-wrap">
                <table className="table" data-testid="admin-inventory-table">
                  <thead>
                    <tr>
                      <th>상품</th>
                      <th>옵션</th>
                      <th className="num">현재 재고</th>
                      <th>상태</th>
                      <th className="num" title="재입고 알림을 신청하고 기다리는 회원 수 (RST-004)">알림 대기</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.content.map((r) => (
                      <tr key={r.optionId} className={`is-clickable ${selected?.optionId === r.optionId ? 'is-selected' : ''}`} onClick={() => setSelected(r)} data-testid="admin-inventory-row" data-option-id={r.optionId}>
                        <td>
                          <strong>{r.productName}</strong>
                          <div className="muted">{r.productCode}</div>
                        </td>
                        <td>
                          {r.color} / {r.size}
                        </td>
                        <td className={`num ${r.stock <= LOW_STOCK_THRESHOLD ? 'text-error' : ''}`} data-testid="admin-inventory-stock">
                          {r.stock}
                        </td>
                        <td>{r.stock === 0 ? <span className="badge badge--error">품절</span> : r.stock <= LOW_STOCK_THRESHOLD ? <span className="badge badge--lime">부족</span> : <span className="badge badge--gray">정상</span>}</td>
                        <td className="num" data-testid="admin-inventory-restock-waiting">
                          {r.restockWaiting > 0 ? <strong className="text-error">{r.restockWaiting}명</strong> : <span className="muted">-</span>}
                        </td>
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
          <InventoryDrawer key={selected.optionId} row={selected} onDone={() => setSelected(undefined)} />
        ) : (
          <aside className="card drawer">
            <p className="muted" style={{ margin: 0 }}>
              목록에서 옵션을 선택하면 재고를 수정하고 이력을 볼 수 있습니다.
            </p>
          </aside>
        )}
      </div>
    </div>
  );
}
