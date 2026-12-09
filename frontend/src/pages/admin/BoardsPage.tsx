// A-007 게시판 관리 — 공지 / 문의 답변 / 리뷰 숨김
import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, boardApi } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, Modal, PageLoading, Stars } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDate } from '../../utils/format';
import type { Inquiry, InquiryType, Notice } from '../../types';

const INQUIRY_TYPES: Record<InquiryType, string> = { ORDER: '주문', DELIVERY: '배송', PRODUCT: '상품', ETC: '기타' };

function NoticeTab() {
  const qc = useQueryClient();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<Notice> | null>(null);
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['notices'], queryFn: boardApi.notices });
  const invalidate = () => qc.invalidateQueries({ queryKey: ['notices'] });
  const save = useMutation({
    mutationFn: (n: { noticeId?: number; title: string; content: string; isPinned: boolean }) => adminApi.saveNotice(n),
    onSuccess: () => {
      invalidate();
      setEditing(null);
      toast('공지가 저장되었습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const remove = useMutation({
    mutationFn: adminApi.deleteNotice,
    onSuccess: () => {
      invalidate();
      toast('공지가 삭제되었습니다.');
    },
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!editing?.title?.trim() || !editing.content?.trim()) return toast('제목과 내용을 입력해 주세요.', 'error');
    save.mutate({ noticeId: editing.noticeId, title: editing.title, content: editing.content, isPinned: !!editing.isPinned });
  };

  return (
    <section className="card" style={{ padding: 0 }}>
      <div style={{ display: 'flex', justifyContent: 'flex-end', padding: 16 }}>
        <button type="button" className="btn btn--accent btn--sm" onClick={() => setEditing({ title: '', content: '', isPinned: false })} data-testid="admin-notice-create-btn">
          + 공지 등록
        </button>
      </div>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data?.length === 0 && <EmptyState title="공지사항이 없습니다" />}
      {!!data?.length && (
        <table className="table" data-testid="admin-notice-table">
          <thead>
            <tr>
              <th>구분</th>
              <th>제목</th>
              <th>작성일</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {data.map((n) => (
              <tr key={n.noticeId}>
                <td>{n.isPinned ? <span className="badge badge--lime">상단 고정</span> : <span className="badge badge--gray">일반</span>}</td>
                <td>{n.title}</td>
                <td className="muted nowrap">{formatDate(n.createdAt)}</td>
                <td className="nowrap">
                  <button type="button" className="btn btn--secondary btn--xs" onClick={() => setEditing(n)}>
                    수정
                  </button>{' '}
                  <button type="button" className="btn btn--danger btn--xs" onClick={() => window.confirm('공지를 삭제할까요?') && remove.mutate(n.noticeId)}>
                    삭제
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {editing && (
        <Modal title={editing.noticeId ? '공지 수정' : '공지 등록'} onClose={() => setEditing(null)} testId="admin-notice-modal">
          <form onSubmit={submit} noValidate>
            <Field label="제목" value={editing.title ?? ''} onChange={(e) => setEditing({ ...editing, title: e.target.value })} testId="admin-notice-title-input" />
            <div className="field">
              <label htmlFor="notice-content">내용</label>
              <textarea id="notice-content" value={editing.content ?? ''} onChange={(e) => setEditing({ ...editing, content: e.target.value })} data-testid="admin-notice-content-input" />
            </div>
            <label className="check">
              <input type="checkbox" checked={!!editing.isPinned} onChange={(e) => setEditing({ ...editing, isPinned: e.target.checked })} />
              상단 고정
            </label>
            <div className="modal__actions">
              <button type="button" className="btn btn--secondary btn--sm" onClick={() => setEditing(null)}>
                취소
              </button>
              <button type="submit" className="btn btn--primary btn--sm" disabled={save.isPending} data-testid="admin-notice-submit-btn">
                저장
              </button>
            </div>
          </form>
        </Modal>
      )}
    </section>
  );
}

function InquiryTab() {
  const qc = useQueryClient();
  const toast = useToast();
  const [type, setType] = useState<InquiryType | ''>('');
  const [target, setTarget] = useState<Inquiry>();
  const [answer, setAnswer] = useState('');
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'inquiries', type], queryFn: () => adminApi.inquiries(type || undefined) });
  const save = useMutation({
    mutationFn: () => adminApi.answerInquiry(target!.inquiryId, answer),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      setTarget(undefined);
      toast('답변이 저장되었습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <section className="card" style={{ padding: 0 }}>
      <div className="filter-bar" style={{ padding: 16, margin: 0 }}>
        <select aria-label="문의 유형" value={type} onChange={(e) => setType(e.target.value as InquiryType | '')} data-testid="admin-inquiry-type-filter">
          <option value="">전체 유형</option>
          {Object.entries(INQUIRY_TYPES).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
        <span className="muted">답변 대기 문의가 먼저 표시됩니다.</span>
      </div>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data?.length === 0 && <EmptyState title="문의가 없습니다" />}
      {!!data?.length && (
        <table className="table" data-testid="admin-inquiry-table">
          <thead>
            <tr>
              <th>상태</th>
              <th>유형</th>
              <th>제목</th>
              <th>회원</th>
              <th>작성일</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {data.map((q) => (
              <tr key={q.inquiryId} data-testid="admin-inquiry-row">
                <td>{q.status === 'ANSWERED' ? <span className="badge badge--dark">답변 완료</span> : <span className="badge badge--lime">답변 대기</span>}</td>
                <td>{INQUIRY_TYPES[q.type]}</td>
                <td>{q.title}</td>
                <td>{q.memberLoginId}</td>
                <td className="muted nowrap">{formatDate(q.createdAt)}</td>
                <td>
                  <button
                    type="button"
                    className="btn btn--secondary btn--xs"
                    onClick={() => {
                      setTarget(q);
                      setAnswer(q.answer ?? '');
                    }}
                    data-testid="admin-inquiry-answer-btn"
                  >
                    {q.status === 'ANSWERED' ? '답변 수정' : '답변하기'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {target && (
        <Modal title={`문의 답변 · ${target.title}`} onClose={() => setTarget(undefined)} testId="admin-inquiry-modal">
          <p className="muted" style={{ marginTop: 0 }}>
            {target.memberLoginId} · {INQUIRY_TYPES[target.type]} {target.orderNo && `· ${target.orderNo}`}
          </p>
          <p style={{ whiteSpace: 'pre-line', background: 'var(--gray-50)', padding: 12, borderRadius: 8 }}>{target.content}</p>
          <div className="field">
            <label htmlFor="answer">답변</label>
            <textarea id="answer" value={answer} onChange={(e) => setAnswer(e.target.value)} data-testid="admin-inquiry-answer-input" />
          </div>
          <div className="modal__actions">
            <button type="button" className="btn btn--secondary btn--sm" onClick={() => setTarget(undefined)}>
              취소
            </button>
            <button type="button" className="btn btn--primary btn--sm" disabled={save.isPending || answer.trim().length < 2} onClick={() => save.mutate()} data-testid="admin-inquiry-submit-btn">
              저장
            </button>
          </div>
        </Modal>
      )}
    </section>
  );
}

function ReviewTab() {
  const qc = useQueryClient();
  const toast = useToast();
  const [keyword, setKeyword] = useState('');
  const [applied, setApplied] = useState('');
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'reviews', applied], queryFn: () => adminApi.reviews(applied || undefined) });
  const toggle = useMutation({
    mutationFn: ({ id, hidden }: { id: number; hidden: boolean }) => adminApi.setReviewHidden(id, hidden),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin', 'reviews'] });
      qc.invalidateQueries({ queryKey: ['reviews'] });
      qc.invalidateQueries({ queryKey: ['product'] });
      toast('리뷰 노출 상태를 변경했습니다.');
    },
  });

  return (
    <section className="card" style={{ padding: 0 }}>
      <form
        className="filter-bar"
        style={{ padding: 16, margin: 0 }}
        onSubmit={(e) => {
          e.preventDefault();
          setApplied(keyword);
        }}
      >
        <input type="search" aria-label="리뷰 검색" placeholder="내용·상품명·아이디" value={keyword} onChange={(e) => setKeyword(e.target.value)} />
        <button type="submit" className="btn btn--primary btn--sm">
          검색
        </button>
      </form>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data?.length === 0 && <EmptyState title="작성된 리뷰가 없습니다" />}
      {!!data?.length && (
        <table className="table" data-testid="admin-review-table">
          <thead>
            <tr>
              <th>상품</th>
              <th>평점</th>
              <th>내용</th>
              <th>작성자</th>
              <th>작성일</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {data.map((r) => (
              <tr key={r.reviewId} style={{ opacity: r.isHidden ? 0.5 : 1 }}>
                <td>{r.productName}</td>
                <td>
                  <Stars rating={r.rating} />
                </td>
                <td style={{ maxWidth: 360 }}>{r.content}</td>
                <td>{r.memberLoginId}</td>
                <td className="muted nowrap">{formatDate(r.createdAt)}</td>
                <td>
                  <button type="button" className="btn btn--secondary btn--xs" onClick={() => toggle.mutate({ id: r.reviewId, hidden: !r.isHidden })} data-testid="admin-review-toggle-btn">
                    {r.isHidden ? '노출' : '숨김'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  );
}

export default function AdminBoardsPage() {
  const [tab, setTab] = useState<'notice' | 'inquiry' | 'review'>('inquiry');
  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>게시판 관리</h1>
          <p>공지 작성, 1:1 문의 답변, 리뷰 숨김 처리</p>
        </div>
      </div>
      <div className="seg" role="tablist" style={{ marginBottom: 16 }}>
        <button type="button" role="tab" aria-pressed={tab === 'inquiry'} onClick={() => setTab('inquiry')} data-testid="admin-boards-tab-inquiry">
          1:1 문의
        </button>
        <button type="button" role="tab" aria-pressed={tab === 'notice'} onClick={() => setTab('notice')} data-testid="admin-boards-tab-notice">
          공지사항
        </button>
        <button type="button" role="tab" aria-pressed={tab === 'review'} onClick={() => setTab('review')} data-testid="admin-boards-tab-review">
          리뷰
        </button>
      </div>
      {tab === 'notice' && <NoticeTab />}
      {tab === 'inquiry' && <InquiryTab />}
      {tab === 'review' && <ReviewTab />}
    </div>
  );
}
