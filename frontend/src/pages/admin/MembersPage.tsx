// A-005 회원 관리 — 연락처·이메일 일부 마스킹, 적립금 지급 · 회수 (PNT-004)
import { type FormEvent, useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type AdminMemberRow } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, Modal, PageLoading, Pagination } from '../../components/ui';
import { PointHistoryTable } from '../../components/PointHistoryTable';
import { errorMessage, isApiError } from '../../api/client';
import { formatDate, maskEmail, maskPhone, won } from '../../utils/format';
import type { MemberStatus } from '../../types';

const STATUS_LABEL: Record<MemberStatus, string> = { ACTIVE: '정상', SUSPENDED: '정지', WITHDRAWN: '탈퇴' };

/** 회원 적립금: 잔액 · 소멸 예정 · 내역, 지급(+) · 회수(-) */
function PointModal({ member, onClose }: { member: AdminMemberRow; onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [page, setPage] = useState(0);
  const [mode, setMode] = useState<'grant' | 'revoke'>('grant');
  const [amount, setAmount] = useState('');
  const [memo, setMemo] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const summary = useQuery({ queryKey: ['admin', 'points', member.memberId], queryFn: () => adminApi.memberPoints(member.memberId) });
  const history = useQuery({
    queryKey: ['admin', 'points', member.memberId, 'history', page],
    queryFn: () => adminApi.memberPointHistory(member.memberId, page),
  });
  const adjust = useMutation({
    mutationFn: () => adminApi.adjustMemberPoints(member.memberId, (mode === 'grant' ? 1 : -1) * Number(amount), memo.trim()),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin', 'points', member.memberId] });
      toast(`${member.loginId} 회원에게 적립금 ${Number(amount).toLocaleString()}원을 ${mode === 'grant' ? '지급' : '회수'}했습니다.`);
      setAmount('');
      setMemo('');
      setPage(0);
    },
    onError: (e) => {
      if (isApiError(e) && e.errors?.length) setErrors(Object.fromEntries(e.errors.map((x) => [x.field === 'pointToUse' ? 'amount' : x.field, x.reason])));
      else toast(errorMessage(e), 'error');
    },
  });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const n = Number(amount);
    const errs: Record<string, string> = {};
    if (!Number.isInteger(n) || n < 1 || n > 1_000_000) errs.amount = '1~1,000,000원 사이로 입력해 주세요.';
    if (!memo.trim() || memo.trim().length > 100) errs.memo = '사유를 1~100자로 입력해 주세요.';
    setErrors(errs);
    if (Object.keys(errs).length === 0) adjust.mutate();
  };
  return (
    <Modal title={`적립금 · ${member.loginId} (${member.name})`} onClose={onClose} testId="admin-point-modal" wide>
      {summary.data && (
        <div className="point-summary">
          <div className="point-summary__card">
            <p>보유 적립금</p>
            <strong data-testid="admin-point-balance">{won(summary.data.balance)}</strong>
          </div>
          <div className="point-summary__card">
            <p>30일 이내 소멸 예정</p>
            <strong>{won(summary.data.expiringSoon)}</strong>
          </div>
        </div>
      )}
      <form onSubmit={submit} noValidate className="point-adjust" data-testid="admin-point-form">
        <fieldset className="issue-mode">
          <legend className="sr-only">처리 구분</legend>
          <label className="check">
            <input type="radio" name="point-mode" checked={mode === 'grant'} onChange={() => setMode('grant')} data-testid="admin-point-mode-grant" /> 지급
          </label>
          <label className="check">
            <input type="radio" name="point-mode" checked={mode === 'revoke'} onChange={() => setMode('revoke')} data-testid="admin-point-mode-revoke" /> 회수
          </label>
        </fieldset>
        <div className="form-grid">
          <Field
            label="금액 (원)"
            inputMode="numeric"
            value={amount}
            onChange={(e) => {
              setAmount(e.target.value.replace(/\D/g, '').slice(0, 7));
              setErrors((x) => ({ ...x, amount: '' }));
            }}
            error={errors.amount}
            testId="admin-point-amount-input"
          />
          <Field
            label="사유"
            maxLength={100}
            value={memo}
            onChange={(e) => {
              setMemo(e.target.value);
              setErrors((x) => ({ ...x, memo: '' }));
            }}
            error={errors.memo}
            testId="admin-point-memo-input"
          />
        </div>
        <button type="submit" className="btn btn--primary btn--sm" disabled={adjust.isPending} data-testid="admin-point-submit-btn">
          {mode === 'grant' ? '지급하기' : '회수하기'}
        </button>
      </form>
      <h3 style={{ margin: '20px 0 8px', fontSize: 15 }}>적립금 내역</h3>
      {history.isLoading && <PageLoading />}
      {history.data && history.data.content.length === 0 && <EmptyState title="적립금 내역이 없습니다" testId="admin-point-history-empty" />}
      {history.data && history.data.content.length > 0 && (
        <>
          <PointHistoryTable rows={history.data.content} testId="admin-point-history" />
          <Pagination page={history.data.page.number} totalPages={history.data.page.totalPages} onChange={setPage} testId="admin-point-pagination" />
        </>
      )}
    </Modal>
  );
}

export default function AdminMembersPage() {
  const qc = useQueryClient();
  const toast = useToast();
  const [keyword, setKeyword] = useState('');
  const [query, setQuery] = useState<{ keyword?: string; from?: string; to?: string; page: number }>({ page: 0 });
  const [pointTarget, setPointTarget] = useState<AdminMemberRow>();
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
                  <th>적립금</th>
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
                      {m.role === 'USER' && (
                        <button type="button" className="btn btn--secondary btn--xs" onClick={() => setPointTarget(m)} data-testid="admin-member-point-btn">
                          적립금
                        </button>
                      )}
                    </td>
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
      {pointTarget && <PointModal member={pointTarget} onClose={() => setPointTarget(undefined)} />}
    </div>
  );
}
