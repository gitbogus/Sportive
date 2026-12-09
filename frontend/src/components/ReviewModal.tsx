import { type FormEvent, useState } from 'react';
import { Modal } from './ui';

export function ReviewModal({
  title,
  initial,
  pending,
  serverError,
  onSubmit,
  onClose,
}: {
  title: string;
  initial?: { rating: number; content: string };
  pending: boolean;
  serverError?: string;
  onSubmit: (rating: number, content: string) => void;
  onClose: () => void;
}) {
  const [rating, setRating] = useState(initial?.rating ?? 0);
  const [content, setContent] = useState(initial?.content ?? '');
  const [error, setError] = useState('');

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (rating < 1) return setError('평점을 선택해 주세요.');
    const len = content.trim().length;
    if (len < 10 || len > 1000) return setError('리뷰 내용은 10~1,000자로 입력해 주세요.');
    setError('');
    onSubmit(rating, content);
  };

  return (
    <Modal title={title} onClose={onClose} testId="review-modal">
      <form onSubmit={submit} noValidate>
        <p className="field-label">평점</p>
        <div className="rating-input" role="radiogroup" aria-label="평점">
          {[1, 2, 3, 4, 5].map((n) => (
            <button key={n} type="button" role="radio" aria-checked={rating === n} aria-label={`${n}점`} className={n <= rating ? 'is-on' : ''} onClick={() => setRating(n)} data-testid={`review-rating-${n}`}>
              ★
            </button>
          ))}
        </div>
        <div className="field" style={{ marginTop: 16 }}>
          <label htmlFor="review-content">리뷰 내용 ({content.trim().length}/1,000)</label>
          <textarea id="review-content" value={content} maxLength={1000} onChange={(e) => setContent(e.target.value)} placeholder="10자 이상 작성해 주세요." data-testid="review-content-input" />
        </div>
        {(error || serverError) && (
          <p className="form-error" role="alert" data-testid="review-error-message">
            {error || serverError}
          </p>
        )}
        <div className="modal__actions">
          <button type="button" className="btn btn--secondary btn--sm" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary btn--sm" disabled={pending} data-testid="review-submit-btn">
            {pending ? '저장 중…' : '저장'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
