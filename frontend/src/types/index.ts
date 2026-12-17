// API 응답 타입 — 백엔드(Spring Boot) DTO와 1:1로 맞춘다.

export type Role = 'USER' | 'ADMIN';
export type MemberStatus = 'ACTIVE' | 'SUSPENDED' | 'WITHDRAWN';

export interface Member {
  memberId: number;
  loginId: string;
  name: string;
  email: string;
  phone: string;
  role: Role;
  status: MemberStatus;
  createdAt: string;
}

export interface Address {
  recipient: string;
  phone: string;
  zipcode: string;
  address1: string;
  address2: string;
}

export interface Category {
  categoryId: number;
  parentId: number | null;
  name: string;
  depth: number;
  children?: Category[];
}

export type ProductStatus = 'ON_SALE' | 'STOPPED';

export interface ProductOption {
  optionId: number;
  productId: number;
  size: string;
  color: string;
  extraPrice: number;
  stock: number;
}

export interface ProductSummary {
  productId: number;
  productCode: string;
  name: string;
  brand: string;
  price: number;
  categoryId: number;
  status: ProductStatus;
  salesCount: number;
  avgRating: number;
  reviewCount: number;
  createdAt: string;
  soldOut: boolean;
  /** 첫 번째 옵션의 색상 — 상품 이미지 색 */
  mainColor: string | null;
  /** 같은 카테고리 안 등록 순번 — 상품 이미지 조합을 고르는 데 쓴다 */
  artIndex: number;
  /** 찜한 회원 수 (WSH-003) */
  wishCount: number;
}

export interface ProductDetail extends ProductSummary {
  description: string;
  options: ProductOption[];
}

export interface PageInfo {
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Page<T> {
  content: T[];
  page: PageInfo;
}

export type SortKey = 'latest' | 'priceAsc' | 'priceDesc' | 'popular';

export interface ProductQuery {
  categoryId?: number;
  q?: string;
  minPrice?: number;
  maxPrice?: number;
  brands?: string[];
  excludeSoldOut?: boolean;
  sort?: SortKey;
  page?: number;
  size?: number;
}

export interface CartItem {
  cartItemId: number;
  optionId: number;
  productId: number;
  categoryId: number;
  productName: string;
  brand: string;
  optionName: string;
  color: string;
  artIndex: number | null;
  unitPrice: number;
  quantity: number;
  stock: number;
  available: boolean;
  unavailableReason?: string;
}

export interface OrderLineRequest {
  optionId: number;
  quantity: number;
}

export type OrderStatus =
  | 'ORDERED'
  | 'PAID'
  | 'PAYMENT_FAILED'
  | 'PREPARING'
  | 'SHIPPING'
  | 'DELIVERED'
  | 'CLAIM_REQUESTED'
  | 'RETURNING'
  | 'CONFIRMED'
  | 'CANCELLED'
  | 'REFUNDED';

export interface OrderItem {
  orderItemId: number;
  productId: number;
  optionId: number;
  productName: string;
  optionName: string;
  unitPrice: number;
  quantity: number;
  lineAmount: number;
  reviewed: boolean;
}

export interface OrderStatusHistory {
  fromStatus: OrderStatus | null;
  toStatus: OrderStatus;
  changedBy: string;
  changedAt: string;
}

export interface Order {
  orderId: number;
  orderNo: string;
  memberId: number;
  memberLoginId: string;
  status: OrderStatus;
  items: OrderItem[];
  itemsAmount: number;
  shippingFee: number;
  /** 쿠폰 할인액 (없으면 0). totalAmount = itemsAmount + shippingFee - couponDiscount - pointUsed */
  couponDiscount: number;
  couponName?: string;
  memberCouponId?: number;
  /** 사용한 적립금 */
  pointUsed: number;
  /** 구매 확정 시 적립한 금액 (확정 전 0) */
  pointEarned: number;
  /** 구매 확정 시 적립 예정 금액 */
  expectedPointEarn: number;
  totalAmount: number;
  receiverName: string;
  receiverPhone: string;
  shippingAddress: string;
  orderedAt: string;
  trackingNo?: string;
  history: OrderStatusHistory[];
  isTest: boolean;
}

// ── 교환 · 반품 (CLM-001 ~ CLM-004) ──
export type ClaimType = 'EXCHANGE' | 'RETURN';
export type ClaimReason = 'CHANGE_OF_MIND' | 'SIZE' | 'DEFECT' | 'WRONG_ITEM';
export type ClaimStatus = 'REQUESTED' | 'APPROVED' | 'REJECTED' | 'COMPLETED';

export interface ClaimItem {
  orderItemId: number;
  productName: string;
  quantity: number;
  oldOptionId: number;
  oldOptionName: string;
  newOptionId: number;
  newOptionName: string;
}

export interface Claim {
  claimId: number;
  orderNo: string;
  memberLoginId: string;
  orderStatus: OrderStatus;
  orderTotalAmount: number;
  type: ClaimType;
  reason: ClaimReason;
  content: string;
  status: ClaimStatus;
  rejectReason?: string;
  /** 반품 배송비 (단순 변심 · 사이즈 반품만 3,000원) */
  returnFee: number;
  /** 반품 완료 시 환불 금액 = 결제 금액 - 반품 배송비 */
  refundAmount?: number;
  requestedBy: string;
  requestedAt: string;
  processedBy?: string;
  processedAt?: string;
  /** 교환 품목 (반품이면 빈 배열) */
  items: ClaimItem[];
}

export interface ClaimItemChoice {
  orderItemId: number;
  productId: number;
  productName: string;
  optionId: number;
  optionName: string;
  unitPrice: number;
  quantity: number;
  options: { optionId: number; name: string; stock: number }[];
}

/** GET /orders/{orderNo}/claim */
export interface ClaimView {
  claim?: Claim;
  canRequest: boolean;
  /** 신청 마감 시각 (신청할 수 없으면 없음) */
  deadline?: string;
  /** 단순 변심 · 사이즈 사유로 반품할 때 차감할 배송비 */
  returnFee: number;
  items: ClaimItemChoice[];
}

export interface ClaimInput {
  type: ClaimType;
  reason: ClaimReason;
  content: string;
  items?: { orderItemId: number; newOptionId: number }[];
}

// ── 관리자 작업 로그 (ADM-009 · ADM-010) ──
export type AuditTargetType = 'PRODUCT' | 'STOCK' | 'ORDER' | 'CLAIM' | 'MEMBER' | 'COUPON' | 'POINT';

export interface AuditLog {
  logId: number;
  adminId: number;
  adminLoginId: string;
  action: string;
  targetType: AuditTargetType;
  targetId: string;
  summary: string;
  before?: Record<string, unknown> | null;
  after?: Record<string, unknown> | null;
  createdAt: string;
}

export type PaymentStatus = 'SUCCESS' | 'FAILED' | 'CANCELLED';

export interface Payment {
  paymentId: number;
  orderNo: string;
  idempotencyKey: string;
  amount: number;
  cardLast4: string;
  status: PaymentStatus;
  failReason?: string;
  paidAt: string;
}

export interface Review {
  reviewId: number;
  productId: number;
  orderItemId?: number;
  memberLoginId: string;
  rating: number;
  content: string;
  createdAt: string;
  isHidden: boolean;
}

export interface Notice {
  noticeId: number;
  title: string;
  content: string;
  isPinned: boolean;
  createdAt: string;
}

export type InquiryType = 'ORDER' | 'DELIVERY' | 'PRODUCT' | 'ETC';

export interface Inquiry {
  inquiryId: number;
  memberId: number;
  memberLoginId: string;
  type: InquiryType;
  title: string;
  content: string;
  orderNo?: string;
  answer?: string;
  answeredAt?: string;
  status: 'WAITING' | 'ANSWERED';
  createdAt: string;
}

export type InventoryChangeType = 'IN' | 'ORDER' | 'CANCEL' | 'ADJUST';

export interface InventoryHistory {
  historyId: number;
  optionId: number;
  changeQty: number;
  afterQty: number;
  type: InventoryChangeType;
  orderNo?: string;
  reason?: string;
  createdBy: string;
  createdAt: string;
}

export interface ApiErrorBody {
  code: string;
  message: string;
  status: number;
  traceId?: string;
  errors?: { field: string; reason: string }[];
}

// ── 쿠폰 (CPN-001 ~ CPN-010) ──
export type DiscountType = 'FIXED' | 'PERCENT';
export type CouponIssueType = 'ADMIN' | 'CODE' | 'SIGNUP';
export type CouponStatus = 'ACTIVE' | 'STOPPED';
export type MemberCouponStatus = 'AVAILABLE' | 'USED' | 'EXPIRED';
export type CouponUnusableReason = 'USED' | 'EXPIRED' | 'NOT_STARTED' | 'STOPPED' | 'MIN_ORDER_AMOUNT';

/** 내 쿠폰함 */
export interface MemberCoupon {
  memberCouponId: number;
  couponId: number;
  name: string;
  discountType: DiscountType;
  discountValue: number;
  maxDiscount?: number;
  minOrderAmount: number;
  status: MemberCouponStatus;
  validFrom: string;
  expiresAt: string;
  expiringSoon: boolean;
  issuedAt: string;
  usedAt?: string;
  usedOrderNo?: string;
}

/** 주문서 쿠폰 목록 항목 */
export interface CouponOption {
  memberCouponId: number;
  name: string;
  discountType: DiscountType;
  discountValue: number;
  maxDiscount?: number;
  minOrderAmount: number;
  expiresAt: string;
  discount: number;
  usable: boolean;
  reason?: CouponUnusableReason;
}

/** 관리자 쿠폰 */
export interface Coupon {
  couponId: number;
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
  issuedCount: number;
  usedCount: number;
  discountTotal: number;
  status: CouponStatus;
  createdBy: string;
  createdAt: string;
}

// ── 적립금 ──
export type PointType = 'EARN' | 'USE' | 'RESTORE' | 'EXPIRE' | 'REVOKE';

export interface PointSummary {
  balance: number;
  /** 30일 안에 소멸될 금액 */
  expiringSoon: number;
  expiringSoonUntil: string;
  /** 이 금액 이상 보유해야 사용 가능 (1,000원) */
  minUsableBalance: number;
  /** 사용 단위 (100원) */
  useUnit: number;
}

export interface PointHistory {
  pointHistoryId: number;
  type: PointType;
  reason: string;
  memo?: string;
  amount: number;
  balanceAfter: number;
  expiresAt?: string;
  orderNo?: string;
  createdAt: string;
}

// ── 고도화 v1.2 2차 ──

/** 찜 (WSH) */
export interface WishItem {
  product: ProductSummary;
  wishedAt: string;
}
export interface WishState {
  productId: number;
  wished: boolean;
  wishCount: number;
}

/** 재입고 알림 신청 (RST) */
export interface RestockRequest {
  requestId: number;
  optionId: number;
  productId: number;
  productName: string;
  color: string;
  size: string;
  status: 'WAITING' | 'NOTIFIED' | 'CANCELLED';
  createdAt: string;
}

/** 알림함 (RST-003) */
export interface AppNotification {
  notificationId: number;
  type: 'RESTOCK' | 'CLAIM';
  title: string;
  message: string;
  linkUrl: string | null;
  read: boolean;
  createdAt: string;
}

/** 검색 자동완성 (UX-001) */
export interface Suggestion {
  type: 'BRAND' | 'PRODUCT';
  text: string;
  productId?: number;
  brand?: string;
}

/** 배송지 (UX-005) */
export interface SavedAddress extends Address {
  addressId: number;
  alias: string;
  isDefault: boolean;
}
export type SavedAddressInput = Address & { alias: string; isDefault?: boolean };
