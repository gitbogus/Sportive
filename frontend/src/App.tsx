import { Route, Routes } from 'react-router-dom';
import UserLayout from './layouts/UserLayout';
import AdminLayout from './layouts/AdminLayout';
import { RequireAdmin, RequireAuth } from './layouts/guards';
import { NotFoundView } from './components/ui';

import HomePage from './pages/user/HomePage';
import ProductListPage from './pages/user/ProductListPage';
import ProductDetailPage from './pages/user/ProductDetailPage';
import CartPage from './pages/user/CartPage';
import CheckoutPage from './pages/user/CheckoutPage';
import OrderCompletePage from './pages/user/OrderCompletePage';
import MyPage from './pages/user/MyPage';
import OrderDetailPage from './pages/user/OrderDetailPage';
import LoginPage from './pages/user/LoginPage';
import SignupPage from './pages/user/SignupPage';
import SupportPage from './pages/user/SupportPage';

import DashboardPage from './pages/admin/DashboardPage';
import AdminProductsPage from './pages/admin/ProductsPage';
import AdminInventoryPage from './pages/admin/InventoryPage';
import AdminOrdersPage from './pages/admin/OrdersPage';
import AdminMembersPage from './pages/admin/MembersPage';
import AdminSalesPage from './pages/admin/SalesPage';
import AdminBoardsPage from './pages/admin/BoardsPage';
import AdminCouponsPage from './pages/admin/CouponsPage';
import AdminAuditLogsPage from './pages/admin/AuditLogsPage';

// 3-1 화면 메뉴 구조: 사용자 U-001~U-008 / 관리자 A-001~A-007
export default function App() {
  return (
    <Routes>
      <Route element={<UserLayout />}>
        <Route index element={<HomePage />} />
        <Route path="products" element={<ProductListPage />} />
        <Route path="products/:id" element={<ProductDetailPage />} />
        <Route path="cart" element={<RequireAuth><CartPage /></RequireAuth>} />
        <Route path="checkout" element={<RequireAuth><CheckoutPage /></RequireAuth>} />
        <Route path="orders/:orderNo/complete" element={<RequireAuth><OrderCompletePage /></RequireAuth>} />
        <Route path="mypage" element={<RequireAuth><MyPage /></RequireAuth>} />
        <Route path="mypage/orders/:orderNo" element={<RequireAuth><OrderDetailPage /></RequireAuth>} />
        <Route path="login" element={<LoginPage />} />
        <Route path="signup" element={<SignupPage />} />
        <Route path="support" element={<SupportPage />} />
        <Route path="*" element={<NotFoundView />} />
      </Route>
      <Route path="admin" element={<RequireAdmin><AdminLayout /></RequireAdmin>}>
        <Route index element={<DashboardPage />} />
        <Route path="products" element={<AdminProductsPage />} />
        <Route path="coupons" element={<AdminCouponsPage />} />
        <Route path="inventory" element={<AdminInventoryPage />} />
        <Route path="orders" element={<AdminOrdersPage />} />
        <Route path="members" element={<AdminMembersPage />} />
        <Route path="sales" element={<AdminSalesPage />} />
        <Route path="boards" element={<AdminBoardsPage />} />
        <Route path="audit-logs" element={<AdminAuditLogsPage />} />
        <Route path="*" element={<NotFoundView />} />
      </Route>
    </Routes>
  );
}
