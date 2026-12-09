// A-002 상품 관리
import { type FormEvent, useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type AdminProductRow, type CreateProductInput } from '../../api';
import { useCategories, useCategoryLookup } from '../../hooks/queries';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, Modal, PageLoading, Pagination } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { formatDate, won } from '../../utils/format';
import type { ProductStatus } from '../../types';

function ProductForm({ onClose }: { onClose: () => void }) {
  const { data: categories } = useCategories();
  const qc = useQueryClient();
  const toast = useToast();
  const [form, setForm] = useState({ name: '', productCode: '', brand: '', categoryId: '', price: '', description: '', status: 'ON_SALE' as ProductStatus });
  const [options, setOptions] = useState([{ size: '', color: '', stock: '' }]);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const create = useMutation({
    mutationFn: (input: CreateProductInput) => adminApi.createProduct(input),
    onSuccess: (p) => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      qc.invalidateQueries({ queryKey: ['products'] });
      toast(`상품이 등록되었습니다. (${p.productCode})`);
      onClose();
    },
    onError: (e) => (isApiError(e) && e.errors ? setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason]))) : toast(errorMessage(e), 'error')),
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    setErrors({});
    create.mutate({
      name: form.name,
      productCode: form.productCode,
      brand: form.brand,
      categoryId: Number(form.categoryId),
      price: Number(form.price),
      description: form.description,
      status: form.status,
      options: options.map((o) => ({ size: o.size, color: o.color, stock: o.stock === '' ? -1 : Number(o.stock) })),
    });
  };

  const optionError = Object.entries(errors).find(([k]) => k.startsWith('options'))?.[1];

  return (
    <Modal title="상품 등록" onClose={onClose} testId="admin-product-form-modal" wide>
      <form onSubmit={submit} noValidate>
        <div className="form-grid">
          <Field label="상품명 *" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} error={errors.name} testId="admin-product-name-input" />
          <Field label="상품 코드 *" placeholder="SPT-011-90001" value={form.productCode} onChange={(e) => setForm({ ...form, productCode: e.target.value })} error={errors.productCode} testId="admin-product-code-input" />
          <Field label="브랜드 *" value={form.brand} onChange={(e) => setForm({ ...form, brand: e.target.value })} error={errors.brand} testId="admin-product-brand-input" />
          <div className={`field ${errors.categoryId ? 'has-error' : ''}`}>
            <label htmlFor="pf-cat">카테고리 *</label>
            <select id="pf-cat" value={form.categoryId} onChange={(e) => setForm({ ...form, categoryId: e.target.value })} data-testid="admin-product-category-select">
              <option value="">선택</option>
              {categories?.map((c) => (
                <optgroup key={c.categoryId} label={c.name}>
                  {c.children?.map((s) => (
                    <option key={s.categoryId} value={s.categoryId}>
                      {s.name}
                    </option>
                  ))}
                </optgroup>
              ))}
            </select>
            {errors.categoryId && <p className="field__error">{errors.categoryId}</p>}
          </div>
          <Field label="판매 가격(원) *" inputMode="numeric" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value.replace(/\D/g, '') })} error={errors.price} testId="admin-product-price-input" />
          <div className="field">
            <label htmlFor="pf-status">판매 상태 *</label>
            <select id="pf-status" value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value as ProductStatus })} data-testid="admin-product-status-select">
              <option value="ON_SALE">판매 중</option>
              <option value="STOPPED">판매 중지</option>
            </select>
          </div>
          <div className="field span-2">
            <label htmlFor="pf-desc">상품 설명</label>
            <textarea id="pf-desc" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} data-testid="admin-product-description-input" />
          </div>
        </div>

        <p className="field-label">옵션 (사이즈 × 색상) · 재고 *</p>
        <div className="option-rows">
          {options.map((o, i) => (
            <div key={i} className="option-row" data-testid="admin-product-option-row">
              <input aria-label={`옵션 ${i + 1} 사이즈`} placeholder="사이즈 (예: 260)" value={o.size} onChange={(e) => setOptions(options.map((x, j) => (j === i ? { ...x, size: e.target.value } : x)))} data-testid="admin-product-option-size-input" />
              <input aria-label={`옵션 ${i + 1} 색상`} placeholder="색상 (예: 블랙)" value={o.color} onChange={(e) => setOptions(options.map((x, j) => (j === i ? { ...x, color: e.target.value } : x)))} data-testid="admin-product-option-color-input" />
              <input aria-label={`옵션 ${i + 1} 재고`} placeholder="재고" inputMode="numeric" value={o.stock} onChange={(e) => setOptions(options.map((x, j) => (j === i ? { ...x, stock: e.target.value.replace(/\D/g, '') } : x)))} data-testid="admin-product-option-stock-input" />
              <button type="button" className="icon-btn" aria-label={`옵션 ${i + 1} 삭제`} disabled={options.length === 1} onClick={() => setOptions(options.filter((_, j) => j !== i))}>
                ✕
              </button>
            </div>
          ))}
        </div>
        <button type="button" className="btn btn--secondary btn--xs" onClick={() => setOptions([...options, { size: '', color: '', stock: '' }])} data-testid="admin-product-add-option-btn">
          + 옵션 추가
        </button>
        {optionError && <p className="form-error">{optionError}</p>}

        <div className="modal__actions">
          <button type="button" className="btn btn--secondary btn--sm" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary btn--sm" disabled={create.isPending} data-testid="admin-product-submit-btn">
            등록
          </button>
        </div>
      </form>
    </Modal>
  );
}

export default function AdminProductsPage() {
  const { data: categories } = useCategories();
  const categoryLookup = useCategoryLookup();
  const qc = useQueryClient();
  const toast = useToast();
  const [keyword, setKeyword] = useState('');
  const [query, setQuery] = useState<{ q?: string; categoryId?: number; status?: ProductStatus; page: number }>({ page: 0 });
  const [formOpen, setFormOpen] = useState(false);
  const [confirmTarget, setConfirmTarget] = useState<AdminProductRow>();

  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'products', query], queryFn: () => adminApi.products(query), placeholderData: keepPreviousData });

  const setStatus = useMutation({
    mutationFn: ({ id, status }: { id: number; status: ProductStatus }) => adminApi.setProductStatus(id, status),
    onSuccess: (_, v) => {
      qc.invalidateQueries({ queryKey: ['admin'] });
      qc.invalidateQueries({ queryKey: ['products'] });
      qc.invalidateQueries({ queryKey: ['product', v.id] });
      toast(v.status === 'STOPPED' ? '판매 중지 처리되었습니다.' : '판매를 재개했습니다.');
      setConfirmTarget(undefined);
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>상품 관리</h1>
          <p>상품 삭제는 판매 중지로 처리합니다 (PRD-009).</p>
        </div>
        <button type="button" className="btn btn--accent btn--sm" onClick={() => setFormOpen(true)} data-testid="admin-product-create-btn">
          + 상품 등록
        </button>
      </div>

      <form
        className="toolbar-card"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery({ ...query, q: keyword || undefined, page: 0 });
        }}
      >
        <label className="sr-only" htmlFor="ap-q">
          상품명·상품 코드 검색
        </label>
        <input id="ap-q" type="search" placeholder="상품명 또는 상품 코드" value={keyword} onChange={(e) => setKeyword(e.target.value)} data-testid="admin-product-search-input" />
        <select aria-label="카테고리" value={query.categoryId ?? ''} onChange={(e) => setQuery({ ...query, categoryId: e.target.value ? Number(e.target.value) : undefined, page: 0 })} data-testid="admin-product-category-filter">
          <option value="">전체 카테고리</option>
          {categories?.map((c) => (
            <option key={c.categoryId} value={c.categoryId}>
              {c.name}
            </option>
          ))}
        </select>
        <select aria-label="판매 상태" value={query.status ?? ''} onChange={(e) => setQuery({ ...query, status: (e.target.value || undefined) as ProductStatus | undefined, page: 0 })} data-testid="admin-product-status-filter">
          <option value="">전체 상태</option>
          <option value="ON_SALE">판매 중</option>
          <option value="STOPPED">판매 중지</option>
        </select>
        <button type="submit" className="btn btn--primary btn--sm" data-testid="admin-product-search-btn">
          검색
        </button>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}개</span>
      </form>

      <div className="card" style={{ padding: 0 }}>
        {isLoading && <PageLoading />}
        {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
        {data && data.content.length === 0 && <EmptyState title="조건에 맞는 상품이 없습니다" />}
        {data && data.content.length > 0 && (
          <div className="table-wrap">
            <table className="table" data-testid="admin-product-table">
              <thead>
                <tr>
                  <th>상품 코드</th>
                  <th>상품명</th>
                  <th>카테고리</th>
                  <th className="num">가격</th>
                  <th className="num">옵션 / 총재고</th>
                  <th className="num">판매량</th>
                  <th>상태</th>
                  <th>등록일</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.content.map((p) => (
                  <tr key={p.productId} data-testid="admin-product-row" data-product-id={p.productId}>
                    <td className="muted nowrap">{p.productCode}</td>
                    <td>
                      <strong>{p.name}</strong>
                      <div className="muted">{p.brand}</div>
                    </td>
                    <td className="muted">{categoryLookup.find(p.categoryId)?.name}</td>
                    <td className="num">{won(p.price)}</td>
                    <td className={`num ${p.totalStock === 0 ? 'text-error' : ''}`}>
                      {p.optionCount} / {p.totalStock.toLocaleString()}
                    </td>
                    <td className="num">{p.salesCount.toLocaleString()}</td>
                    <td>{p.status === 'ON_SALE' ? <span className="badge badge--success">판매 중</span> : <span className="badge badge--gray">판매 중지</span>}</td>
                    <td className="muted nowrap">{formatDate(p.createdAt)}</td>
                    <td className="nowrap">
                      {p.status === 'ON_SALE' ? (
                        <button type="button" className="btn btn--danger btn--xs" onClick={() => setConfirmTarget(p)} data-testid="admin-product-stop-btn">
                          판매 중지
                        </button>
                      ) : (
                        <button type="button" className="btn btn--secondary btn--xs" onClick={() => setStatus.mutate({ id: p.productId, status: 'ON_SALE' })} data-testid="admin-product-resume-btn">
                          판매 재개
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
      {data && <Pagination page={data.page.number} totalPages={data.page.totalPages} onChange={(p) => setQuery({ ...query, page: p })} />}

      {formOpen && <ProductForm onClose={() => setFormOpen(false)} />}
      {confirmTarget && (
        <Modal title="판매 중지" onClose={() => setConfirmTarget(undefined)} testId="admin-product-stop-modal">
          <p style={{ marginTop: 0 }}>
            <strong>{confirmTarget.name}</strong> 상품을 판매 중지할까요?
          </p>
          <p className="muted">목록·검색에서 제외되고, 상세 화면에는 '판매 종료'로 표시됩니다. 과거 주문 이력은 유지됩니다.</p>
          <div className="modal__actions">
            <button type="button" className="btn btn--secondary btn--sm" onClick={() => setConfirmTarget(undefined)}>
              취소
            </button>
            <button type="button" className="btn btn--primary btn--sm" disabled={setStatus.isPending} onClick={() => setStatus.mutate({ id: confirmTarget.productId, status: 'STOPPED' })} data-testid="admin-product-stop-confirm-btn">
              판매 중지
            </button>
          </div>
        </Modal>
      )}
    </div>
  );
}
