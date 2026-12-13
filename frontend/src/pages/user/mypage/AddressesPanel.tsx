// 마이페이지 "배송지 관리" (UX-005) — 최대 10개, 기본 배송지 1개
import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { addressApi } from '../../../api';
import { errorMessage, isApiError } from '../../../api/client';
import { useToast } from '../../../hooks/useToast';
import { EmptyState, ErrorState, Field, Modal, PageLoading } from '../../../components/ui';
import { formatPhone, onlyHangul, validators } from '../../../utils/rules';
import type { SavedAddress, SavedAddressInput } from '../../../types';

const MAX = 10;
const EMPTY: SavedAddressInput = { alias: '', recipient: '', phone: '', zipcode: '', address1: '', address2: '', isDefault: false };

function AddressForm({ initial, onClose }: { initial?: SavedAddress; onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [form, setForm] = useState<SavedAddressInput>(initial ? { ...initial } : EMPTY);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const save = useMutation({
    mutationFn: () => (initial ? addressApi.update(initial.addressId, form) : addressApi.create(form)),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['addresses'] });
      qc.invalidateQueries({ queryKey: ['my-address'] });
      toast(initial ? '배송지를 수정했어요.' : '배송지를 추가했어요.');
      onClose();
    },
    onError: (e) => {
      if (isApiError(e) && e.errors?.length) setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason])));
      else toast(errorMessage(e), 'error');
    },
  });

  const set = (k: keyof SavedAddressInput) => (e: { target: { value: string } }) => {
    const raw = e.target.value;
    const v = k === 'recipient' ? onlyHangul(raw) : k === 'phone' ? formatPhone(raw) : k === 'zipcode' ? raw.replace(/\D/g, '').slice(0, 5) : raw;
    setForm((f) => ({ ...f, [k]: v }));
    setErrors((x) => ({ ...x, [k]: '' }));
  };

  const submit = (e: FormEvent) => {
    e.preventDefault();
    const errs: Record<string, string> = {
      alias: form.alias.trim() && form.alias.trim().length <= 20 ? '' : '배송지 이름을 1~20자로 입력해 주세요.',
      recipient: validators.koreanName(form.recipient),
      phone: validators.phone(form.phone),
      zipcode: /^\d{5}$/.test(form.zipcode) ? '' : '우편번호 5자리를 입력해 주세요.',
      address1: validators.required('주소')(form.address1),
    };
    setErrors(errs);
    if (Object.values(errs).every((x) => !x)) save.mutate();
  };

  return (
    <Modal title={initial ? '배송지 수정' : '배송지 추가'} onClose={onClose} testId="address-form-modal">
      <form onSubmit={submit} noValidate data-testid="address-form">
        <div className="form-grid">
          <Field label="배송지 이름" placeholder="예: 집, 회사" maxLength={20} value={form.alias} onChange={set('alias')} error={errors.alias} testId="address-alias-input" />
          <Field label="받는 분" placeholder="한글만 입력" maxLength={20} value={form.recipient} onChange={set('recipient')} error={errors.recipient} testId="address-recipient-input" />
          <Field label="연락처" placeholder="010-0000-0000" inputMode="numeric" maxLength={13} value={form.phone} onChange={set('phone')} error={errors.phone} testId="address-phone-input" />
          <Field label="우편번호" inputMode="numeric" maxLength={5} value={form.zipcode} onChange={set('zipcode')} error={errors.zipcode} testId="address-zipcode-input" />
          <div className="span-2">
            <Field label="주소" maxLength={200} value={form.address1} onChange={set('address1')} error={errors.address1} testId="address-address1-input" />
          </div>
          <div className="span-2">
            <Field label="상세 주소" maxLength={200} value={form.address2} onChange={set('address2')} error={errors.address2} testId="address-address2-input" />
          </div>
        </div>
        {!initial?.isDefault && (
          <label className="check" style={{ marginTop: 12 }}>
            <input type="checkbox" checked={!!form.isDefault} onChange={(e) => setForm((f) => ({ ...f, isDefault: e.target.checked }))} data-testid="address-default-check" /> 기본
            배송지로 설정
          </label>
        )}
        <div className="modal__actions">
          <button type="button" className="btn btn--secondary btn--sm" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary btn--sm" disabled={save.isPending} data-testid="address-save-btn">
            저장
          </button>
        </div>
      </form>
    </Modal>
  );
}

export function AddressesPanel() {
  const qc = useQueryClient();
  const toast = useToast();
  const [editing, setEditing] = useState<SavedAddress | 'new'>();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['addresses'], queryFn: addressApi.list });
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['addresses'] });
    qc.invalidateQueries({ queryKey: ['my-address'] });
  };
  const makeDefault = useMutation({
    mutationFn: (id: number) => addressApi.makeDefault(id),
    onSuccess: () => {
      refresh();
      toast('기본 배송지를 바꿨어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const remove = useMutation({
    mutationFn: (id: number) => addressApi.remove(id),
    onSuccess: () => {
      refresh();
      toast('배송지를 삭제했어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  if (isLoading) return <PageLoading />;
  if (isError || !data) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;
  const full = data.length >= MAX;

  return (
    <section aria-labelledby="addr-title">
      <div className="panel-head">
        <h2 id="addr-title" className="panel-title">
          배송지 관리 <span className="muted">{data.length}/{MAX}</span>
        </h2>
        <button type="button" className="btn btn--primary btn--sm" disabled={full} onClick={() => setEditing('new')} data-testid="address-add-btn">
          배송지 추가
        </button>
      </div>
      {full && <p className="summary__hint">배송지는 최대 {MAX}개까지 저장할 수 있어요.</p>}
      {data.length === 0 && <EmptyState testId="mypage-addresses-empty" title="저장된 배송지가 없습니다" description="자주 쓰는 배송지를 저장해 두면 주문서에서 바로 고를 수 있어요." />}
      <ul className="address-list" data-testid="mypage-address-list">
        {data.map((a) => (
          <li key={a.addressId} className={`address-card ${a.isDefault ? 'is-default' : ''}`} data-testid="mypage-address-item" data-address-id={a.addressId}>
            <div className="address-card__head">
              <strong data-testid="mypage-address-alias">{a.alias}</strong>
              {a.isDefault && (
                <span className="badge badge--lime" data-testid="mypage-address-default-badge">
                  기본 배송지
                </span>
              )}
            </div>
            <p>
              {a.recipient} · {a.phone}
            </p>
            <p className="muted">
              ({a.zipcode}) {a.address1} {a.address2}
            </p>
            <div className="address-card__actions">
              {!a.isDefault && (
                <button type="button" className="link-btn" disabled={makeDefault.isPending} onClick={() => makeDefault.mutate(a.addressId)} data-testid="mypage-address-default-btn">
                  기본으로 설정
                </button>
              )}
              <button type="button" className="link-btn" onClick={() => setEditing(a)} data-testid="mypage-address-edit-btn">
                수정
              </button>
              <button
                type="button"
                className="link-btn"
                disabled={remove.isPending}
                onClick={() => window.confirm(`'${a.alias}' 배송지를 삭제할까요?`) && remove.mutate(a.addressId)}
                data-testid="mypage-address-delete-btn"
              >
                삭제
              </button>
            </div>
          </li>
        ))}
      </ul>
      {editing && <AddressForm initial={editing === 'new' ? undefined : editing} onClose={() => setEditing(undefined)} />}
    </section>
  );
}
