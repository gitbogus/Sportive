// U-008 고객센터 — 공지사항 / 1:1 문의
import { type FormEvent, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { boardApi, orderApi } from '../../api';
import { qk } from '../../hooks/queries';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, PageLoading } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { formatDate } from '../../utils/format';
import type { InquiryType } from '../../types';

const INQUIRY_TYPES: Record<InquiryType, string> = { ORDER: '주문', DELIVERY: '배송', PRODUCT: '상품', ETC: '기타' };

function Notices() {
  const [open, setOpen] = useState<number | null>(null);
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['notices'], queryFn: boardApi.notices });
  if (isLoading) return <PageLoading />;
  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;
  if (!data?.length) return <EmptyState title="등록된 공지사항이 없습니다" />;
  return (
    <ul className="accordion" data-testid="support-notice-list">
      {data.map((n) => (
        <li key={n.noticeId}>
          <button type="button" className="accordion__btn" aria-expanded={open === n.noticeId} onClick={() => setOpen(open === n.noticeId ? null : n.noticeId)} data-testid="support-notice-item">
            {n.isPinned && <span className="badge badge--lime">공지</span>}
            <span className="title">{n.title}</span>
            <time>{formatDate(n.createdAt)}</time>
          </button>
          {open === n.noticeId && (
            <div className="accordion__panel" data-testid="support-notice-content">
              {n.content}
            </div>
          )}
        </li>
      ))}
    </ul>
  );
}

function Inquiries() {
  const qc = useQueryClient();
  const toast = useToast();
  const [writing, setWriting] = useState(false);
  const [open, setOpen] = useState<number | null>(null);
  const [form, setForm] = useState<{ type: InquiryType; title: string; content: string; orderNo: string }>({ type: 'ORDER', title: '', content: '', orderNo: '' });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const list = useQuery({ queryKey: ['my-inquiries'], queryFn: boardApi.myInquiries });
  const orders = useQuery({ queryKey: [...qk.orders, { months: 12 }], queryFn: () => orderApi.list({ months: 12 }), enabled: writing });

  const create = useMutation({
    mutationFn: () => boardApi.createInquiry({ type: form.type, title: form.title, content: form.content, orderNo: form.orderNo || undefined }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['my-inquiries'] });
      setWriting(false);
      setForm({ type: 'ORDER', title: '', content: '', orderNo: '' });
      toast('문의가 등록되었습니다.');
    },
    onError: (e) => (isApiError(e) && e.errors ? setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason]))) : toast(errorMessage(e), 'error')),
  });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    const errs = Object.fromEntries(
      Object.entries({
        title: form.title.trim().length >= 2 ? '' : '제목은 2자 이상 입력해 주세요.',
        content: form.content.trim().length >= 10 ? '' : '내용은 10자 이상 입력해 주세요.',
      }).filter(([, v]) => v),
    );
    setErrors(errs);
    if (!Object.keys(errs).length) create.mutate();
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 16 }}>
        {!writing && (
          <button type="button" className="btn btn--primary btn--sm" onClick={() => setWriting(true)} data-testid="support-inquiry-write-btn">
            문의하기
          </button>
        )}
      </div>
      {writing && (
        <form className="form-section" onSubmit={onSubmit} noValidate data-testid="support-inquiry-form">
          <div className="form-grid">
            <div className="field">
              <label htmlFor="inq-type">문의 유형</label>
              <select id="inq-type" value={form.type} onChange={(e) => setForm({ ...form, type: e.target.value as InquiryType })} data-testid="support-inquiry-type-select">
                {Object.entries(INQUIRY_TYPES).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="inq-order">관련 주문 (선택)</label>
              <select id="inq-order" value={form.orderNo} onChange={(e) => setForm({ ...form, orderNo: e.target.value })} data-testid="support-inquiry-order-select">
                <option value="">선택 안 함</option>
                {orders.data?.map((o) => (
                  <option key={o.orderNo} value={o.orderNo}>
                    {o.orderNo} · {o.items[0].productName}
                  </option>
                ))}
              </select>
            </div>
            <div className="span-2">
              <Field label="제목" value={form.title} maxLength={100} onChange={(e) => setForm({ ...form, title: e.target.value })} error={errors.title} testId="support-inquiry-title-input" />
            </div>
            <div className={`field span-2 ${errors.content ? 'has-error' : ''}`}>
              <label htmlFor="inq-content">내용</label>
              <textarea id="inq-content" value={form.content} onChange={(e) => setForm({ ...form, content: e.target.value })} data-testid="support-inquiry-content-input" />
              {errors.content && <p className="field__error">{errors.content}</p>}
            </div>
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="submit" className="btn btn--primary btn--sm" disabled={create.isPending} data-testid="support-inquiry-submit-btn">
              등록
            </button>
            <button type="button" className="btn btn--secondary btn--sm" onClick={() => setWriting(false)}>
              취소
            </button>
          </div>
        </form>
      )}
      {list.isLoading && <PageLoading />}
      {list.isError && <ErrorState message={errorMessage(list.error)} onRetry={() => list.refetch()} />}
      {list.data?.length === 0 && !writing && <EmptyState title="작성한 문의가 없습니다" description="궁금한 점을 남겨 주시면 답변해 드립니다." />}
      {!!list.data?.length && (
        <ul className="accordion" data-testid="support-inquiry-list">
          {list.data.map((q) => (
            <li key={q.inquiryId}>
              <button type="button" className="accordion__btn" aria-expanded={open === q.inquiryId} onClick={() => setOpen(open === q.inquiryId ? null : q.inquiryId)} data-testid="support-inquiry-item">
                <span className={`badge ${q.status === 'ANSWERED' ? 'badge--dark' : 'badge--gray'}`} data-testid="support-inquiry-status">
                  {q.status === 'ANSWERED' ? '답변 완료' : '답변 대기'}
                </span>
                <span className="badge badge--gray">{INQUIRY_TYPES[q.type]}</span>
                <span className="title">{q.title}</span>
                <time>{formatDate(q.createdAt)}</time>
              </button>
              {open === q.inquiryId && (
                <div className="accordion__panel">
                  {q.orderNo && <p className="muted" style={{ margin: '0 0 8px' }}>관련 주문: {q.orderNo}</p>}
                  {q.content}
                  {q.answer && (
                    <div className="answer-box">
                      <strong>SPORTIVE 답변</strong> · {q.answeredAt && formatDate(q.answeredAt)}
                      <div style={{ marginTop: 6 }}>{q.answer}</div>
                    </div>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export default function SupportPage() {
  const [params, setParams] = useSearchParams();
  const { member } = useAuth();
  const location = useLocation();
  const tab = params.get('tab') === 'inquiry' ? 'inquiry' : 'notice';

  return (
    <div className="container" style={{ maxWidth: 960 }}>
      <div className="page-head">
        <h1>고객센터</h1>
        <p className="muted" style={{ margin: '8px 0 0' }}>
          운영 시간 평일 10:00 – 17:00 (가상)
        </p>
      </div>
      <div className="tabs" role="tablist" style={{ marginTop: 0, position: 'static' }}>
        <button type="button" role="tab" aria-selected={tab === 'notice'} onClick={() => setParams({})} data-testid="support-tab-notice">
          공지사항
        </button>
        <button type="button" role="tab" aria-selected={tab === 'inquiry'} onClick={() => setParams({ tab: 'inquiry' })} data-testid="support-tab-inquiry">
          1:1 문의
        </button>
      </div>
      {tab === 'notice' && <Notices />}
      {tab === 'inquiry' &&
        (member ? (
          <Inquiries />
        ) : (
          <EmptyState
            title="로그인이 필요합니다"
            description="1:1 문의는 회원만 작성·조회할 수 있습니다."
            action={
              <Link to="/login" state={{ from: location }} className="btn btn--primary btn--sm">
                로그인
              </Link>
            }
          />
        ))}
    </div>
  );
}
