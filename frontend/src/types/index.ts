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
  totalAmount: number;
  receiverName: string;
  receiverPhone: string;
  shippingAddress: string;
  orderedAt: string;
  trackingNo?: string;
  history: OrderStatusHistory[];
  isTest: boolean;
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
