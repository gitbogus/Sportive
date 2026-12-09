// A-005 회원 관리 — 연락처·이메일 일부 마스킹
import { useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, PageLoading, Pagination } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDate, maskEmail, maskPhone, won } from '../../utils/format';
import type { MemberStatus } from '../../types';

const STATUS_LABEL: Record<MemberStatus, string> = { ACTIVE: '정상', SUSPENDED: '정지', WITHDRAWN: '탈퇴' };

export default function AdminMembersPage() {
  const qc = useQueryClient();
  const toast = useToast();
  const [keyword, setKeyword] = useState('');
  const [query, setQuery] = useState<{ keyword?: string; from?: string; to?: string; page: number }>({ page: 0 });
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'members', query], queryFn: () => adminApi.members(query), placeholderData: keepPreviousData });

  const setStatus = useMutation({
    mutationFn: ({ id, status }: { id: number; status: MemberStatus }) => adminApi.setMemberStatus(id, status),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      toast('회원 상태가 변경되었습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>회원 관리</h1>
          <p>정지 회원은 로그인할 수 없습니다 (BR-008).</p>
        </div>
      </div>
      <form
        className="toolbar-card"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery({ ...query, keyword: keyword || undefined, page: 0 });
        }}
      >
        <input type="search" aria-label="아이디 또는 이름" placeholder="아이디 또는 이름" value={keyword} onChange={(e) => setKeyword(e.target.value)} data-testid="admin-member-search-input" />
        <span className="muted">가입일</span>
        <input type="date" aria-label="가입 시작일" value={query.from ?? ''} onChange={(e) => setQuery({ ...query, from: e.target.value || undefined, page: 0 })} />
        <span aria-hidden="true">~</span>
        <input type="date" aria-label="가입 종료일" value={query.to ?? ''} onChange={(e) => setQuery({ ...query, to: e.target.value || undefined, page: 0 })} />
        <button type="submit" className="btn btn--primary btn--sm">
          검색
        </button>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}명</span>
      </form>
      <div className="card" style={{ padding: 0 }}>
        {isLoading && <PageLoading />}
        {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
        {data?.content.length === 0 && <EmptyState title="조건에 맞는 회원이 없습니다" />}
        {!!data?.content.length && (
          <div className="table-wrap">
            <table className="table" data-testid="admin-member-table">
              <thead>
                <tr>
                  <th>아이디</th>
                  <th>이름</th>
                  <th>연락처</th>
                  <th>이메일</th>
                  <th>권한</th>
                  <th className="num">주문 / 구매액</th>
                  <th>가입일</th>
                  <th>상태</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((m) => (
                  <tr key={m.memberId} data-testid="admin-member-row" data-member-id={m.memberId}>
                    <td>
                      <strong>{m.loginId}</strong>
                    </td>
                    <td>{m.name}</td>
                    <td className="muted nowrap">{maskPhone(m.phone)}</td>
                    <td className="muted">{maskEmail(m.email)}</td>
                    <td>{m.role === 'ADMIN' ? <span className="badge badge--dark">관리자</span> : <span className="badge badge--gray">회원</span>}</td>
                    <td className="num">
                      {m.orderCount}건 / {won(m.totalPaid)}
                    </td>
                    <td className="muted nowrap">{formatDate(m.createdAt)}</td>
                    <td>
                      <select
                        aria-label={`${m.loginId} 상태`}
                        value={m.status}
                        disabled={m.role === 'ADMIN' || setStatus.isPending}
                        onChange={(e) => setStatus.mutate({ id: m.memberId, status: e.target.value as MemberStatus })}
                        className="input"
                        style={{ height: 34, width: 90 }}
                        data-testid="admin-member-status-select"
                      >
                        {Object.entries(STATUS_LABEL).map(([k, v]) => (
                          <option key={k} value={k}>
                            {v}
                          </option>
                        ))}
                      </select>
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
