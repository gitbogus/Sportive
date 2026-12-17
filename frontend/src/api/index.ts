// 화면에서 사용하는 API 함수 — Spring Boot 백엔드(/api/v1, 기획서 5-3 핵심 엔드포인트)를 호출한다.
import type {
  Address,
  AuditLog,
  AuditTargetType,
  Claim,
  ClaimInput,
  ClaimStatus,
  ClaimView,
  CartItem,
  Category,
  Coupon,
  CouponOption,
  CouponStatus,
  DiscountType,
  CouponIssueType,
  MemberCoupon,
  MemberCouponStatus,
  PointHistory,
  PointSummary,
  Inquiry,
  InquiryType,
  InventoryHistory,
  Member,
  MemberStatus,
  Notice,
  Order,
  OrderLineRequest,
  OrderStatus,
  Page,
  Payment,
  ProductDetail,
  ProductQuery,
  ProductStatus,
  ProductSummary,
  Review,
  AppNotification,
  RestockRequest,
  SavedAddress,
  SavedAddressInput,
  Suggestion,
  WishItem,
  WishState,
} from '../types';
import { http, TOKEN_KEY } from './client';

const data = <T>(p: Promise<{ data: T }>) => p.then((r) => r.data);

const productParams = (q: ProductQuery) => ({ ...q, brand: q.brands?.join(','), brands: undefined });

// ── 인증·회원 ──
export const authApi = {
  login: async (loginId: string, password: string) => {
    const res = await data(http.post<{ accessToken: string; expiresIn: number; member: Member }>('/auth/login', { loginId, password }));
    localStorage.setItem(TOKEN_KEY, res.accessToken);
    return res.member;
  },
  /** 이 기기 로그아웃: 서버의 Refresh 토큰 폐기 + 쿠키 삭제 */
  logout: async () => {
    await http.post('/auth/logout').catch(() => undefined);
    localStorage.removeItem(TOKEN_KEY);
  },
  /** 모든 기기에서 로그아웃 (MEM-004) */
  logoutAll: async () => {
    await http.post('/auth/logout-all');
    localStorage.removeItem(TOKEN_KEY);
  },
  clearLocal: () => localStorage.removeItem(TOKEN_KEY),
  hasToken: () => !!localStorage.getItem(TOKEN_KEY),
  me: () => data(http.get<Member>('/members/me')),
  checkLoginId: (loginId: string) => data(http.get<{ available: boolean }>('/auth/check-id', { params: { loginId } })),
  signup: (input: { loginId: string; password: string; name: string; email: string; phone: string }) => data(http.post<Member>('/auth/signup', input)),
  updateMe: (input: { name: string; phone: string; address?: Address }) => data(http.patch<Member>('/members/me', input)),
  // 저장된 주소가 없으면 본문이 비어 있다
  myAddress: async () => (await data(http.get<Address | ''>('/members/me/address'))) || null,
  changePassword: (current: string, next: string) => data(http.patch<void>('/members/me/password', { current, next })),
  withdraw: () => data(http.delete<void>('/members/me')),
};

// ── 상품 ──
export interface ProductReviews {
  reviewCount: number;
  avgRating: number;
  distribution: { score: number; count: number }[];
  content: Review[];
}

export const productApi = {
  categories: () => data(http.get<Category[]>('/categories')),
  brands: () => data(http.get<string[]>('/brands')),
  list: (q: ProductQuery) => data(http.get<Page<ProductSummary>>('/products', { params: productParams(q) })),
  detail: (id: number) => data(http.get<ProductDetail>(`/products/${id}`)),
  reviews: (id: number, sort: 'latest' | 'rating') => data(http.get<ProductReviews>(`/products/${id}/reviews`, { params: { sort } })),
  suggest: (q: string) => data(http.get<Suggestion[]>('/products/suggest', { params: { q } })),
  /** RCV-002 최근 본 상품: 보낸 순서대로, 판매 중인 상품만 */
  batch: (ids: number[]) => data(http.get<ProductSummary[]>('/products/batch', { params: { ids: ids.join(',') } })),
};

// ── 찜 ──
export const wishlistApi = {
  list: (page = 0) => data(http.get<Page<WishItem>>('/wishlist', { params: { page, size: 12 } })),
  ids: () => data(http.get<number[]>('/wishlist/ids')),
  add: (productId: number) => data(http.put<WishState>(`/wishlist/${productId}`)),
  remove: (productId: number) => data(http.delete<WishState>(`/wishlist/${productId}`)),
};

// ── 재입고 알림 · 알림함 ──
export const restockApi = {
  mine: (productId?: number) => data(http.get<RestockRequest[]>('/restock-requests', { params: { productId } })),
  request: (optionId: number) => data(http.post<RestockRequest>('/restock-requests', { optionId })),
  cancel: (requestId: number) => data(http.delete<void>(`/restock-requests/${requestId}`)),
};
export const notificationApi = {
  list: (page = 0) => data(http.get<Page<AppNotification>>('/notifications', { params: { page, size: 10 } })),
  unread: () => data(http.get<{ unread: number }>('/notifications/unread-count')),
  read: (id: number) => data(http.patch<{ unread: number }>(`/notifications/${id}/read`)),
  readAll: () => data(http.patch<{ unread: number }>('/notifications/read-all')),
};

// ── 배송지 ──
export const addressApi = {
  list: () => data(http.get<SavedAddress[]>('/members/me/addresses')),
  create: (input: SavedAddressInput) => data(http.post<SavedAddress>('/members/me/addresses', input)),
  update: (id: number, input: SavedAddressInput) => data(http.put<SavedAddress>(`/members/me/addresses/${id}`, input)),
  makeDefault: (id: number) => data(http.patch<SavedAddress>(`/members/me/addresses/${id}/default`)),
  remove: (id: number) => data(http.delete<void>(`/members/me/addresses/${id}`)),
};

// ── 장바구니 ──
export const cartApi = {
  list: () => data(http.get<CartItem[]>('/cart-items')),
  add: (optionId: number, quantity: number) => data(http.post<void>('/cart-items', { optionId, quantity })),
  update: (cartItemId: number, quantity: number) => data(http.patch<void>(`/cart-items/${cartItemId}`, { quantity })),
  remove: (ids: number[]) => data(http.delete<void>('/cart-items', { params: { ids: ids.join(',') } })),
  clear: () => data(http.delete<void>('/cart-items')),
};

// ── 주문·결제 ──
export interface CreateOrderInput {
  lines: OrderLineRequest[];
  fromCart: boolean;
  receiverName: string;
  receiverPhone: string;
  zipcode: string;
  address1: string;
  address2: string;
  memberCouponId?: number;
  pointToUse?: number;
}
export interface OrderPreview {
  items: CartItem[];
  itemsAmount: number;
  shippingFee: number;
  couponDiscount: number;
  /** 실제로 할인에 반영된 쿠폰 (쓸 수 없는 쿠폰을 보냈으면 없음) */
  memberCouponId?: number;
  /** 실제로 반영된 적립금 (100원 단위, 한도까지) */
  pointUsed: number;
  totalAmount: number;
  pointBalance: number;
  maxUsablePoint: number;
  expectedPointEarn: number;
  freeShippingThreshold: number;
  /** 무료 배송까지 남은 상품 금액 (0이면 무료 배송) */
  amountToFreeShipping: number;
  coupons: CouponOption[];
}
export type OrderDetailResponse = { order: Order; payment: Payment | null };

export const orderApi = {
  preview: (lines: OrderLineRequest[], memberCouponId?: number, pointToUse?: number) =>
    data(http.post<OrderPreview>('/orders/preview', { lines, memberCouponId, pointToUse })),
  create: (input: CreateOrderInput) => data(http.post<Order>('/orders', input)),
  list: (params: { status?: OrderStatus; months?: number }) => data(http.get<Order[]>('/orders', { params })),
  detail: (orderNo: string) => data(http.get<OrderDetailResponse>(`/orders/${orderNo}`)),
  cancel: (orderNo: string) => data(http.post<Order>(`/orders/${orderNo}/cancel`)),
  confirm: (orderNo: string) => data(http.post<Order>(`/orders/${orderNo}/confirm`)),
  claim: (orderNo: string) => data(http.get<ClaimView>(`/orders/${orderNo}/claim`)),
  requestClaim: (orderNo: string, input: ClaimInput) => data(http.post<Claim>(`/orders/${orderNo}/claims`, input)),
  // 3333 카드는 서버가 5초 지연하므로 타임아웃을 넉넉히 둔다
  pay: (orderNo: string, cardNumber: string, idempotencyKey: string) =>
    data(http.post<Payment>('/payments', { orderNo, cardNumber }, { headers: { 'Idempotency-Key': idempotencyKey }, timeout: 15_000 })),
};

// ── 쿠폰 ──
export const couponApi = {
  mine: (status?: MemberCouponStatus) => data(http.get<MemberCoupon[]>('/coupons/me', { params: { status } })),
  claim: (code: string) => data(http.post<MemberCoupon>('/coupons/claim', { code })),
};

// ── 적립금 ──
export const pointApi = {
  mine: () => data(http.get<PointSummary>('/points/me')),
  history: (page = 0) => data(http.get<Page<PointHistory>>('/points/me/history', { params: { page, size: 10 } })),
};

// ── 리뷰 ──
export type MyReview = Review & { productName: string };
export const reviewApi = {
  create: (orderItemId: number, rating: number, content: string) => data(http.post<Review>('/reviews', { orderItemId, rating, content })),
  mine: () => data(http.get<MyReview[]>('/reviews/me')),
  update: (id: number, rating: number, content: string) => data(http.patch<void>(`/reviews/${id}`, { rating, content })),
  remove: (id: number) => data(http.delete<void>(`/reviews/${id}`)),
};

// ── 고객센터 ──
export const boardApi = {
  notices: () => data(http.get<Notice[]>('/notices')),
  myInquiries: () => data(http.get<Inquiry[]>('/inquiries/me')),
  createInquiry: (input: { type: InquiryType; title: string; content: string; orderNo?: string }) => data(http.post<Inquiry>('/inquiries', input)),
};

// ── 관리자 ──
export interface DailySales {
  date: string;
  orderCount: number;
  sales: number;
  refund: number;
}
export interface DashboardData {
  productCount: number;
  onSaleCount: number;
  memberCount: number;
  newMembersToday: number;
  ordersToday: number;
  salesToday: number;
  recentOrders: Order[];
  lowStock: { optionId: number; productId: number; productName: string; optionName: string; stock: number }[];
  lowStockCount: number;
  daily: DailySales[];
  pendingShipments: number;
  waitingInquiries: number;
}
export type AdminProductRow = ProductSummary & { totalStock: number; optionCount: number };
export interface InventoryRow {
  optionId: number;
  productId: number;
  productCode: string;
  productName: string;
  size: string;
  color: string;
  stock: number;
  status: ProductStatus;
  /** 재입고 알림 대기 회원 수 (RST-004) */
  restockWaiting: number;
}
export interface BulkStatusResult {
  status: OrderStatus;
  requested: number;
  succeeded: string[];
  failed: { orderNo: string; code: string; message: string }[];
}
export type AdminMemberRow = Member & { orderCount: number; totalPaid: number };
export interface SalesData {
  daily: DailySales[];
  monthly: { month: string; orderCount: number; sales: number; refund: number }[];
  topProducts: { productId: number; productName: string; quantity: number; amount: number }[];
  byCategory: { categoryId: number; name: string; quantity: number; amount: number }[];
}
export interface CreateProductInput {
  name: string;
  productCode: string;
  brand: string;
  categoryId: number;
  price: number;
  description: string;
  status: ProductStatus;
  options: { size: string; color: string; stock: number }[];
}
export type AdminReviewRow = Review & { productName: string };
export interface CreateCouponInput {
  name: string;
  code?: string;
  discountType: DiscountType;
  discountValue: number;
  maxDiscount?: number;
  minOrderAmount: number;
  validFrom: string;
  validTo: string;
  validDays?: number;
  issueType: CouponIssueType;
  totalQuantity?: number;
}

export interface AdminProductQuery {
  q?: string;
  categoryId?: number;
  status?: ProductStatus;
  page?: number;
}
export interface AdminInventoryQuery {
  q?: string;
  lowOnly?: boolean;
  page?: number;
}
export interface AdminOrderQuery {
  keyword?: string;
  from?: string;
  to?: string;
  status?: OrderStatus;
  page?: number;
}
export interface AdminMemberQuery {
  keyword?: string;
  from?: string;
  to?: string;
  page?: number;
}

export const adminApi = {
  dashboard: () => data(http.get<DashboardData>('/admin/dashboard')),
  products: (q: AdminProductQuery) => data(http.get<Page<AdminProductRow>>('/admin/products', { params: q })),
  createProduct: (input: CreateProductInput) => data(http.post<ProductSummary>('/admin/products', input)),
  setProductStatus: (id: number, status: ProductStatus) => data(http.patch<void>(`/admin/products/${id}`, { status })),
  inventory: (q: AdminInventoryQuery) => data(http.get<Page<InventoryRow>>('/admin/inventory', { params: q })),
  adjustInventory: (optionId: number, quantity: number, reason: string) => data(http.patch<void>(`/admin/inventory/${optionId}`, { quantity, reason })),
  inventoryHistory: (optionId: number) => data(http.get<InventoryHistory[]>(`/admin/inventory/${optionId}/history`)),
  orders: (q: AdminOrderQuery) => data(http.get<Page<Order>>('/admin/orders', { params: q })),
  changeOrderStatus: (orderNo: string, status: OrderStatus) => data(http.patch<Order>(`/admin/orders/${orderNo}/status`, { status })),
  changeOrderStatusBulk: (orderNos: string[], status: OrderStatus) =>
    data(http.patch<BulkStatusResult>('/admin/orders/status', { orderNos, status })),
  members: (q: AdminMemberQuery) => data(http.get<Page<AdminMemberRow>>('/admin/members', { params: q })),
  setMemberStatus: (id: number, status: MemberStatus) => data(http.patch<void>(`/admin/members/${id}/status`, { status })),
  memberPoints: (id: number) => data(http.get<PointSummary>(`/admin/members/${id}/points`)),
  memberPointHistory: (id: number, page = 0) =>
    data(http.get<Page<PointHistory>>(`/admin/members/${id}/points/history`, { params: { page, size: 10 } })),
  adjustMemberPoints: (id: number, amount: number, memo: string) =>
    data(http.post<PointSummary>(`/admin/members/${id}/points`, { amount, memo })),
  sales: (from: string, to: string) => data(http.get<SalesData>('/admin/sales', { params: { from, to } })),
  inquiries: (type?: InquiryType) => data(http.get<Inquiry[]>('/admin/inquiries', { params: { type } })),
  answerInquiry: (id: number, answer: string) => data(http.patch<void>(`/admin/inquiries/${id}/answer`, { answer })),
  saveNotice: (input: { noticeId?: number; title: string; content: string; isPinned: boolean }) =>
    data(input.noticeId ? http.patch<Notice>(`/admin/notices/${input.noticeId}`, input) : http.post<Notice>('/admin/notices', input)),
  deleteNotice: (id: number) => data(http.delete<void>(`/admin/notices/${id}`)),
  reviews: (keyword?: string) => data(http.get<AdminReviewRow[]>('/admin/reviews', { params: { keyword } })),
  setReviewHidden: (id: number, isHidden: boolean) => data(http.patch<void>(`/admin/reviews/${id}`, { isHidden })),
  coupons: (q: { status?: CouponStatus; page?: number }) => data(http.get<Page<Coupon>>('/admin/coupons', { params: q })),
  createCoupon: (input: CreateCouponInput) => data(http.post<Coupon>('/admin/coupons', input)),
  updateCoupon: (id: number, input: { name?: string; status?: CouponStatus }) => data(http.patch<Coupon>(`/admin/coupons/${id}`, input)),
  issueCoupon: (id: number, target: { memberIds: number[] } | { all: true }) =>
    data(http.post<{ issued: number; skipped: number }>(`/admin/coupons/${id}/issue`, target)),
  claims: (q: { status?: ClaimStatus; page?: number }) => data(http.get<Page<Claim>>('/admin/claims', { params: q })),
  processClaim: (id: number, action: 'APPROVE' | 'REJECT' | 'COMPLETE', rejectReason?: string) =>
    data(http.patch<Claim>(`/admin/claims/${id}`, { action, rejectReason })),
  auditLogs: (q: { from?: string; to?: string; admin?: string; targetType?: AuditTargetType; targetId?: string; page?: number }) =>
    data(http.get<Page<AuditLog>>('/admin/audit-logs', { params: q })),
};
