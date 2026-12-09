// A-001 관리자 대시보드
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api';
import { BarChart } from '../../components/BarChart';
import { ErrorState, PageLoading, StatusBadge } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDateTime, won } from '../../utils/format';

export default function DashboardPage() {
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'dashboard'], queryFn: adminApi.dashboard });
  if (isLoading) return <PageLoading />;
  if (isError || !data) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;

  const total30 = data.daily.reduce((s, d) => s + d.sales - d.refund, 0);

  return (
    <div data-testid="admin-dashboard">
      <div className="admin-head">
        <div>
          <h1>대시보드</h1>
          <p>오늘의 운영 현황 (Asia/Seoul 기준, 테스트 데이터 제외)</p>
        </div>
      </div>

      <div className="stat-grid">
        <div className="stat stat--dark">
          <p className="stat__label">오늘 매출</p>
          <p className="stat__value" data-testid="admin-dashboard-sales-today">
            {won(data.salesToday)}
          </p>
          <p className="stat__sub">결제 완료 − 환불</p>
        </div>
        <div className="stat">
          <p className="stat__label">오늘 주문</p>
          <p className="stat__value" data-testid="admin-dashboard-orders-today">
            {data.ordersToday.toLocaleString()}건
          </p>
        </div>
        <div className="stat">
          <p className="stat__label">판매 중 / 전체 상품</p>
          <p className="stat__value" data-testid="admin-dashboard-product-count">
            {data.onSaleCount.toLocaleString()} <span style={{ fontSize: 16, color: 'var(--gray-500)' }}>/ {data.productCount.toLocaleString()}</span>
          </p>
        </div>
        <div className="stat">
          <p className="stat__label">회원 수</p>
          <p className="stat__value" data-testid="admin-dashboard-member-count">
            {data.memberCount.toLocaleString()}명
          </p>
          <p className="stat__sub">오늘 신규 {data.newMembersToday}명</p>
        </div>
      </div>

      <div className="dash-grid">
        <section className="card">
          <h2>
            최근 30일 일별 매출 <span className="muted" style={{ fontSize: 13, fontWeight: 600 }}>합계 {won(total30)}</span>
          </h2>
          <BarChart
            ariaLabel="최근 30일 일별 매출 막대 차트"
            testId="admin-dashboard-sales-chart"
            format={won}
            data={data.daily.map((d) => ({ key: d.date, label: d.date.slice(5).replace('-', '/'), value: d.sales - d.refund }))}
          />
        </section>
        <section className="card">
          <h2>처리 대기</h2>
          <ul className="pending-list">
            <li>
              <Link to="/admin/orders?status=PAID" data-testid="admin-dashboard-pending-shipments">
                배송 준비 대기 주문 <strong>{data.pendingShipments}</strong>
              </Link>
            </li>
            <li>
              <Link to="/admin/boards" data-testid="admin-dashboard-waiting-inquiries">
                미답변 문의 <strong>{data.waitingInquiries}</strong>
              </Link>
            </li>
            <li>
              <Link to="/admin/inventory?low=1">
                재고 부족 옵션 (10개 이하) <strong className={data.lowStockCount ? 'text-error' : ''}>{data.lowStockCount}</strong>
              </Link>
            </li>
          </ul>
        </section>
      </div>

      <div className="dash-grid">
        <section className="card">
          <h2>
            최근 주문 <Link to="/admin/orders">전체 보기</Link>
          </h2>
          <div className="table-wrap">
            <table className="table" data-testid="admin-dashboard-recent-orders">
              <thead>
                <tr>
                  <th>주문번호</th>
                  <th>회원</th>
                  <th>상태</th>
                  <th className="num">금액</th>
                  <th>주문일시</th>
                </tr>
              </thead>
              <tbody>
                {data.recentOrders.map((o) => (
                  <tr key={o.orderNo}>
                    <td className="nowrap">
                      <Link to={`/admin/orders?keyword=${o.orderNo}`}>{o.orderNo}</Link>
                    </td>
                    <td>{o.memberLoginId}</td>
                    <td>
                      <StatusBadge status={o.status} />
                    </td>
                    <td className="num">{won(o.totalAmount)}</td>
                    <td className="muted nowrap">{formatDateTime(o.orderedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
        <section className="card">
          <h2>
            재고 부족 <Link to="/admin/inventory?low=1">재고 관리</Link>
          </h2>
          <table className="table" data-testid="admin-dashboard-low-stock">
            <tbody>
              {data.lowStock.map((s) => (
                <tr key={s.optionId}>
                  <td>
                    {s.productName}
                    <div className="muted">{s.optionName}</div>
                  </td>
                  <td className={`num ${s.stock === 0 ? 'text-error' : ''}`}>{s.stock === 0 ? '품절' : `${s.stock}개`}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      </div>
    </div>
  );
}
