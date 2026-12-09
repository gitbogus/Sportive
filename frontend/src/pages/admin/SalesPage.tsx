// A-006 매출 관리 — 매출 = 결제 완료 − 환불 (ADM-006)
import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type SalesData } from '../../api';
import { BarChart } from '../../components/BarChart';
import { ErrorState, PageLoading } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { seoulDateKey, won } from '../../utils/format';

function downloadCsv(data: SalesData, from: string, to: string) {
  const rows = [['날짜', '주문 수', '결제 금액', '환불 금액', '순매출'], ...data.daily.map((d) => [d.date, d.orderCount, d.sales, d.refund, d.sales - d.refund])];
  const csv = '﻿' + rows.map((r) => r.join(',')).join('\n');
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = `sportive-sales-${from}_${to}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

export default function AdminSalesPage() {
  const [range, setRange] = useState({ from: seoulDateKey(new Date(Date.now() - 29 * 86_400_000)), to: seoulDateKey(new Date()) });
  const [view, setView] = useState<'daily' | 'monthly'>('daily');
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'sales', range], queryFn: () => adminApi.sales(range.from, range.to) });

  const preset = (days: number) => setRange({ from: seoulDateKey(new Date(Date.now() - (days - 1) * 86_400_000)), to: seoulDateKey(new Date()) });
  const totals = data?.daily.reduce((s, d) => ({ orders: s.orders + d.orderCount, sales: s.sales + d.sales, refund: s.refund + d.refund }), { orders: 0, sales: 0, refund: 0 });
  const maxCat = Math.max(1, ...(data?.byCategory.map((c) => c.amount) ?? [1]));

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>매출 관리</h1>
          <p>테스트 데이터(is_test)는 집계에서 제외합니다.</p>
        </div>
        {data && (
          <button type="button" className="btn btn--secondary btn--sm" onClick={() => downloadCsv(data, range.from, range.to)} data-testid="admin-sales-csv-btn">
            CSV 내보내기
          </button>
        )}
      </div>

      <div className="toolbar-card">
        <input type="date" aria-label="시작일" value={range.from} onChange={(e) => setRange({ ...range, from: e.target.value })} data-testid="admin-sales-from-input" />
        <span aria-hidden="true">~</span>
        <input type="date" aria-label="종료일" value={range.to} onChange={(e) => setRange({ ...range, to: e.target.value })} data-testid="admin-sales-to-input" />
        <div className="seg" role="group" aria-label="기간 빠른 선택">
          <button type="button" onClick={() => preset(7)}>
            7일
          </button>
          <button type="button" onClick={() => preset(30)}>
            30일
          </button>
          <button type="button" onClick={() => preset(90)}>
            90일
          </button>
        </div>
      </div>

      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data && totals && (
        <>
          <div className="stat-grid">
            <div className="stat stat--dark">
              <p className="stat__label">순매출</p>
              <p className="stat__value" data-testid="admin-sales-net">
                {won(totals.sales - totals.refund)}
              </p>
            </div>
            <div className="stat">
              <p className="stat__label">결제 금액</p>
              <p className="stat__value">{won(totals.sales)}</p>
            </div>
            <div className="stat">
              <p className="stat__label">환불 금액</p>
              <p className="stat__value">{won(totals.refund)}</p>
            </div>
            <div className="stat">
              <p className="stat__label">결제 주문 수</p>
              <p className="stat__value">{totals.orders.toLocaleString()}건</p>
            </div>
          </div>

          <section className="card" style={{ marginBottom: 16 }}>
            <h2>
              {view === 'daily' ? '일별 순매출' : '월별 순매출'}
              <span className="seg" role="group" aria-label="집계 단위">
                <button type="button" aria-pressed={view === 'daily'} onClick={() => setView('daily')}>
                  일별
                </button>
                <button type="button" aria-pressed={view === 'monthly'} onClick={() => setView('monthly')}>
                  월별
                </button>
              </span>
            </h2>
            <BarChart
              ariaLabel={view === 'daily' ? '일별 순매출 막대 차트' : '월별 순매출 막대 차트'}
              testId="admin-sales-chart"
              format={won}
              data={
                view === 'daily'
                  ? data.daily.map((d) => ({ key: d.date, label: d.date.slice(5).replace('-', '/'), value: d.sales - d.refund }))
                  : data.monthly.map((m) => ({ key: m.month, label: m.month, value: m.sales - m.refund }))
              }
            />
            <details style={{ marginTop: 12 }}>
              <summary style={{ cursor: 'pointer', fontSize: 14, fontWeight: 600 }}>표로 보기</summary>
              <div className="table-wrap" style={{ maxHeight: 360, marginTop: 8 }}>
                <table className="table" data-testid="admin-sales-table">
                  <thead>
                    <tr>
                      <th>{view === 'daily' ? '날짜' : '월'}</th>
                      <th className="num">주문 수</th>
                      <th className="num">결제 금액</th>
                      <th className="num">환불 금액</th>
                      <th className="num">순매출</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(view === 'daily' ? data.daily.map((d) => ({ k: d.date, ...d })) : data.monthly.map((m) => ({ k: m.month, ...m }))).map((r) => (
                      <tr key={r.k}>
                        <td>{r.k}</td>
                        <td className="num">{r.orderCount}</td>
                        <td className="num">{won(r.sales)}</td>
                        <td className="num">{won(r.refund)}</td>
                        <td className="num">
                          <strong>{won(r.sales - r.refund)}</strong>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </details>
          </section>

          <div className="dash-grid">
            <section className="card">
              <h2>상품별 판매량 TOP 20</h2>
              <div className="table-wrap">
                <table className="table" data-testid="admin-sales-top-products">
                  <thead>
                    <tr>
                      <th>순위</th>
                      <th>상품</th>
                      <th className="num">판매 수량</th>
                      <th className="num">매출</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.topProducts.map((p, i) => (
                      <tr key={p.productId}>
                        <td>
                          <strong>{i + 1}</strong>
                        </td>
                        <td>{p.productName}</td>
                        <td className="num">{p.quantity.toLocaleString()}</td>
                        <td className="num">{won(p.amount)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
            <section className="card">
              <h2>카테고리별 매출</h2>
              <ul style={{ listStyle: 'none', padding: 0, margin: 0 }} data-testid="admin-sales-by-category">
                {data.byCategory.map((c) => (
                  <li key={c.categoryId} style={{ marginBottom: 14 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 14, marginBottom: 4 }}>
                      <span style={{ fontWeight: 700 }}>{c.name}</span>
                      <span>{won(c.amount)}</span>
                    </div>
                    <div className="dist-bar" style={{ height: 10 }}>
                      <span style={{ width: `${(c.amount / maxCat) * 100}%` }} />
                    </div>
                  </li>
                ))}
              </ul>
            </section>
          </div>
        </>
      )}
    </div>
  );
}
