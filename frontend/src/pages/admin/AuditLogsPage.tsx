// A-009 작업 로그 (ADM-010): 기간 · 작업자 · 대상 필터, 변경 전 · 후 비교. 수정 · 삭제 기능은 없다 (BR-032)
import { type FormEvent, useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api';
import { errorMessage } from '../../api/client';
import { EmptyState, ErrorState, PageLoading, Pagination } from '../../components/ui';
import { AUDIT_ACTION_LABEL, AUDIT_TARGET_LABEL, formatDateTime, seoulDateKey } from '../../utils/format';
import type { AuditLog, AuditTargetType } from '../../types';

const show = (v: unknown) => (v == null ? '-' : typeof v === 'object' ? JSON.stringify(v) : String(v));

/** 바뀐 항목만 "항목: 이전 → 이후"로 보여 준다 */
function Diff({ log }: { log: AuditLog }) {
  const before = log.before ?? {};
  const after = log.after ?? {};
  const keys = [...new Set([...Object.keys(before), ...Object.keys(after)])];
  if (keys.length === 0) return <span className="muted">-</span>;
  return (
    <dl className="audit-diff" data-testid="admin-audit-diff">
      {keys.map((k) => (
        <div key={k} style={{ display: 'contents' }}>
          <dt>{k}</dt>
          <dd className="before">{k in before ? show(before[k]) : ''}</dd>
          <dd>
            {k in before ? '→ ' : ''}
            <strong>{k in after ? show(after[k]) : '(삭제)'}</strong>
          </dd>
        </div>
      ))}
    </dl>
  );
}

export default function AdminAuditLogsPage() {
  const today = seoulDateKey(new Date());
  const monthAgo = seoulDateKey(new Date(Date.now() - 29 * 86_400_000));
  const [form, setForm] = useState({ admin: '', targetId: '' });
  const [query, setQuery] = useState<{ from: string; to: string; admin?: string; targetType?: AuditTargetType; targetId?: string; page: number }>({
    from: monthAgo,
    to: today,
    page: 0,
  });
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'audit-logs', query],
    queryFn: () => adminApi.auditLogs(query),
    placeholderData: keepPreviousData,
  });

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    setQuery({ ...query, admin: form.admin.trim() || undefined, targetId: form.targetId.trim() || undefined, page: 0 });
  };

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>작업 로그</h1>
          <p>상품 · 재고 · 주문 상태 · 교환/반품 · 회원 상태 · 쿠폰 · 적립금 변경 기록입니다. 기록은 수정하거나 지울 수 없습니다.</p>
        </div>
      </div>
      <form className="toolbar-card" onSubmit={onSearch}>
        <input type="date" aria-label="시작일" value={query.from} onChange={(e) => setQuery({ ...query, from: e.target.value, page: 0 })} data-testid="admin-audit-from-input" />
        <span aria-hidden="true">~</span>
        <input type="date" aria-label="종료일" value={query.to} onChange={(e) => setQuery({ ...query, to: e.target.value, page: 0 })} data-testid="admin-audit-to-input" />
        <select
          aria-label="대상 유형"
          value={query.targetType ?? ''}
          onChange={(e) => setQuery({ ...query, targetType: (e.target.value || undefined) as AuditTargetType | undefined, page: 0 })}
          data-testid="admin-audit-target-select"
        >
          <option value="">전체 대상</option>
          {Object.entries(AUDIT_TARGET_LABEL).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
        <input type="search" aria-label="작업자 아이디" placeholder="작업자 아이디" value={form.admin} onChange={(e) => setForm({ ...form, admin: e.target.value })} data-testid="admin-audit-admin-input" />
        <input type="search" aria-label="대상 ID" placeholder="대상 ID (주문번호 등)" value={form.targetId} onChange={(e) => setForm({ ...form, targetId: e.target.value })} data-testid="admin-audit-target-id-input" />
        <button type="submit" className="btn btn--primary btn--sm" data-testid="admin-audit-search-btn">
          검색
        </button>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}건</span>
      </form>

      <div className="card" style={{ padding: 0 }}>
        {isLoading && <PageLoading />}
        {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
        {data?.content.length === 0 && <EmptyState title="조건에 맞는 작업 기록이 없습니다" testId="admin-audit-empty" />}
        {!!data?.content.length && (
          <div className="table-wrap">
            <table className="table" data-testid="admin-audit-table">
              <thead>
                <tr>
                  <th>일시</th>
                  <th>작업자</th>
                  <th>작업</th>
                  <th>대상</th>
                  <th>내용</th>
                  <th>변경 전 → 후</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((l) => (
                  <tr key={l.logId} data-testid="admin-audit-row" data-action={l.action} data-target-id={l.targetId}>
                    <td className="muted nowrap">{formatDateTime(l.createdAt)}</td>
                    <td>{l.adminLoginId}</td>
                    <td className="nowrap">{AUDIT_ACTION_LABEL[l.action] ?? l.action}</td>
                    <td className="nowrap">
                      {AUDIT_TARGET_LABEL[l.targetType]} <span className="muted">{l.targetId}</span>
                    </td>
                    <td>{l.summary}</td>
                    <td>
                      <Diff log={l} />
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
  );
}
