// 적립금 내역 표 — 마이페이지(PNT-009) · 관리자 회원 관리(PNT-004) 공용
import { Link } from 'react-router-dom';
import type { PointHistory } from '../types';
import { formatDate, formatDateTime, POINT_REASON_LABEL, POINT_TYPE_LABEL, signedWon, won } from '../utils/format';

export function PointHistoryTable({ rows, linkOrders = false, testId = 'point-history' }: { rows: PointHistory[]; linkOrders?: boolean; testId?: string }) {
  return (
    <div className="table-wrap">
      <table className="table table--stack" data-testid={testId}>
        <thead>
          <tr>
            <th scope="col">일시</th>
            <th scope="col">구분</th>
            <th scope="col">내용</th>
            <th scope="col" className="num">
              금액
            </th>
            <th scope="col" className="num">
              잔액
            </th>
          </tr>
        </thead>
        <tbody>
          {rows.map((h) => (
            <tr key={h.pointHistoryId} data-testid={`${testId}-row`} data-type={h.type}>
              <td data-label="일시">{formatDateTime(h.createdAt)}</td>
              <td data-label="구분">
                <span className={`point-type point-type--${h.type.toLowerCase()}`}>{POINT_TYPE_LABEL[h.type] ?? h.type}</span>
              </td>
              <td data-label="내용">
                {POINT_REASON_LABEL[h.reason] ?? h.reason}
                {h.memo && <span className="muted"> · {h.memo}</span>}
                {h.orderNo &&
                  (linkOrders ? (
                    <Link to={`/mypage/orders/${h.orderNo}`} className="muted" style={{ marginLeft: 6 }}>
                      {h.orderNo}
                    </Link>
                  ) : (
                    <span className="muted" style={{ marginLeft: 6 }}>
                      {h.orderNo}
                    </span>
                  ))}
                {h.expiresAt && h.type === 'EARN' && <div className="muted" style={{ fontSize: 12 }}>{formatDate(h.expiresAt)}까지</div>}
              </td>
              <td data-label="금액" className={`num ${h.amount > 0 ? 'point-plus' : 'point-minus'}`} data-testid={`${testId}-amount`}>
                {signedWon(h.amount)}
              </td>
              <td data-label="잔액" className="num">{won(h.balanceAfter)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
