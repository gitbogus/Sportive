import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { Logo } from './UserLayout';

const MENU = [
  { to: '/admin', label: '대시보드', end: true, id: 'dashboard' },
  { to: '/admin/products', label: '상품 관리', id: 'products' },
  { to: '/admin/inventory', label: '재고 관리', id: 'inventory' },
  { to: '/admin/orders', label: '주문 관리', id: 'orders' },
  { to: '/admin/coupons', label: '쿠폰 관리', id: 'coupons' },
  { to: '/admin/members', label: '회원 관리', id: 'members' },
  { to: '/admin/sales', label: '매출 관리', id: 'sales' },
  { to: '/admin/boards', label: '게시판 관리', id: 'boards' },
  { to: '/admin/audit-logs', label: '작업 로그', id: 'audit-logs' },
];

export default function AdminLayout() {
  const { member, logout } = useAuth();
  const navigate = useNavigate();
  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <div className="admin-sidebar__brand">
          <Logo light />
          <span className="admin-sidebar__tag">ADMIN</span>
        </div>
        <nav aria-label="관리자 메뉴">
          <ul>
            {MENU.map((m) => (
              <li key={m.to}>
                <NavLink to={m.to} end={m.end} data-testid={`admin-nav-${m.id}`}>
                  {m.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <div className="admin-sidebar__foot">
          <p>{member?.name} ({member?.loginId})</p>
          <Link to="/">쇼핑몰로 이동</Link>
          <button
            type="button"
            onClick={async () => {
              await logout();
              navigate('/');
            }}
          >
            로그아웃
          </button>
        </div>
      </aside>
      <main className="admin-main" id="main">
        <Outlet />
      </main>
    </div>
  );
}
