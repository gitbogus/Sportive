package com.sportive.claim;

import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.claim.ClaimDtos.Action;
import com.sportive.claim.ClaimDtos.ClaimDto;
import com.sportive.claim.ClaimDtos.ClaimItemDto;
import com.sportive.claim.ClaimDtos.ClaimRequest;
import com.sportive.claim.ClaimDtos.ClaimView;
import com.sportive.claim.ClaimDtos.ExchangeItemRequest;
import com.sportive.claim.ClaimDtos.ItemChoice;
import com.sportive.claim.ClaimDtos.OptionChoice;
import com.sportive.claim.ClaimDtos.Reason;
import com.sportive.claim.ClaimDtos.Status;
import com.sportive.claim.ClaimDtos.Type;
import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.inventory.StockService;
import com.sportive.notification.NotificationService;
import com.sportive.order.Order;
import com.sportive.order.OrderAutoService;
import com.sportive.order.OrderItem;
import com.sportive.order.OrderRepository;
import com.sportive.order.OrderService;
import com.sportive.order.OrderStatus;
import com.sportive.security.AuthMember;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 교환 · 반품 (CLM-001 ~ CLM-004, BR-030). 실물 회수는 없고 신청 → 승인 · 거절 → 회수 완료의 상태 흐름만 다룬다.
 *
 * <pre>
 * 주문: DELIVERED ─신청─▶ CLAIM_REQUESTED ─거절─▶ DELIVERED (자동 확정은 남은 기간부터)
 *                                       └승인─▶ RETURNING ─반품 회수 완료─▶ REFUNDED (재고 · 쿠폰 · 적립금 복구, 반품 배송비 차감)
 *                                                          └교환 회수 완료─▶ PREPARING (옵션 교체 · 재고 이동 · 새 운송장)
 * </pre>
 *
 * 처리할 때마다 주문 행을 먼저 잠그고(결제 · 자동 확정과 같은 순서) 클레임 행을 잠근 뒤 상태를 다시 확인한다.
 */
@Service
@Transactional
public class ClaimService {

	/** 반품 배송비 (BR-030). 단순 변심 · 사이즈 사유만 받는다 */
	public static final int RETURN_SHIPPING_FEE = 3_000;
	public static final int MAX_CONTENT = 500;
	public static final int MAX_REJECT_REASON = 200;

	private final NamedParameterJdbcTemplate jdbc;
	private final OrderRepository orderRepository;
	private final OrderService orderService;
	private final StockService stockService;
	private final NotificationService notificationService;
	private final AuditLogService audit;
	private final Clock clock;

	public ClaimService(NamedParameterJdbcTemplate jdbc, OrderRepository orderRepository, OrderService orderService, StockService stockService,
			NotificationService notificationService, AuditLogService audit, Clock clock) {
		this.jdbc = jdbc;
		this.orderRepository = orderRepository;
		this.orderService = orderService;
		this.stockService = stockService;
		this.notificationService = notificationService;
		this.audit = audit;
		this.clock = clock;
	}

	/** 반품 배송비: 반품이고 판매자 책임이 아니면 3,000원 (결제 금액을 넘지 않게) */
	public static int returnFee(Type type, Reason reason, int totalAmount) {
		if (type != Type.RETURN || reason == null || reason.sellerFault()) {
			return 0;
		}
		return Math.max(0, Math.min(RETURN_SHIPPING_FEE, totalAmount));
	}

	// ───────────────────────── 회원 ─────────────────────────

	/** 주문 상세 화면용: 신청 내역, 신청 가능 여부 · 마감, 교환 가능한 옵션 */
	@Transactional(readOnly = true)
	public ClaimView view(AuthMember me, String orderNo) {
		Order o = orderService.findOwn(me, orderNo);
		Instant now = clock.instant();
		Optional<ClaimDto> claim = findByOrderId(o.getId());
		boolean canRequest = claim.isEmpty() && OrderAutoService.claimWindowOpen(o, now);
		return new ClaimView(claim.orElse(null), canRequest, canRequest ? OrderAutoService.claimDeadline(o, now) : null,
				returnFee(Type.RETURN, Reason.CHANGE_OF_MIND, o.getTotalAmount()), canRequest ? choices(o) : List.of());
	}

	/** CLM-001: 교환 · 반품 신청 (주문 단위, 본인 주문만) */
	public ClaimDto request(AuthMember me, String orderNo, ClaimRequest req) {
		Order own = orderService.findOwn(me, orderNo);
		if (!own.getMember().getId().equals(me.memberId())) {
			throw ApiException.forbidden("본인의 주문만 교환 · 반품을 신청할 수 있습니다.");
		}
		String content = Rules.trim(req == null ? null : req.content());
		Rules.errors()
				.require(req != null && req.type() != null, "type", "교환 또는 반품을 선택해 주세요.")
				.require(req != null && req.reason() != null, "reason", "사유를 선택해 주세요.")
				.require(!content.isEmpty() && content.length() <= MAX_CONTENT, "content", "내용을 1~" + MAX_CONTENT + "자로 입력해 주세요.")
				.throwIfAny();

		Order o = orderRepository.lockByOrderNo(orderNo).orElseThrow();
		Instant now = clock.instant();
		if (exists(o.getId())) {
			throw notAllowed("이미 교환 · 반품을 신청한 주문입니다.");
		}
		if (o.getStatus() != OrderStatus.DELIVERED) {
			throw notAllowed("배송 완료된 주문만 교환 · 반품을 신청할 수 있습니다.");
		}
		if (!OrderAutoService.claimWindowOpen(o, now)) {
			throw notAllowed("교환 · 반품 신청 기간(배송 완료 후 7일)이 지났습니다.");
		}
		Map<Long, Long> exchange = req.type() == Type.EXCHANGE ? exchangeOptions(o, req.items()) : Map.of();

		int fee = returnFee(req.type(), req.reason(), o.getTotalAmount());
		Long claimId = jdbc.queryForObject("""
				INSERT INTO order_claim (order_id, type, reason, content, return_fee, requested_by, requested_at)
				VALUES (:o, :type, :reason, :content, :fee, :by, :at) RETURNING claim_id
				""", new MapSqlParameterSource("o", o.getId()).addValue("type", req.type().name()).addValue("reason", req.reason().name())
				.addValue("content", content).addValue("fee", fee).addValue("by", me.loginId()).addValue("at", Timestamp.from(now)), Long.class);
		for (OrderItem it : o.getItems()) {
			if (exchange.containsKey(it.getId())) {
				jdbc.update("""
						INSERT INTO order_claim_item (claim_id, order_item_id, old_option_id, new_option_id)
						VALUES (:c, :i, :old, :new)""", new MapSqlParameterSource("c", claimId).addValue("i", it.getId())
						.addValue("old", it.getOptionId()).addValue("new", exchange.get(it.getId())));
			}
		}
		o.changeStatus(OrderStatus.CLAIM_REQUESTED, me.loginId(), now); // 신청 중에는 자동 구매 확정 대상이 아니다
		return get(claimId, o);
	}

	/**
	 * 교환 옵션 검증 (CLM-004): 같은 상품의 같은 가격 옵션만. 지정하지 않은 품목은 같은 옵션으로 재발송한다.
	 * 다른 옵션으로 바꾸면 신청 시점에도 재고를 확인한다 (최종 확인은 회수 완료 시점).
	 */
	private Map<Long, Long> exchangeOptions(Order o, List<ExchangeItemRequest> requested) {
		Map<Long, OrderItem> items = new LinkedHashMap<>();
		o.getItems().forEach(it -> items.put(it.getId(), it));
		Map<Long, Long> result = new LinkedHashMap<>();
		items.values().forEach(it -> result.put(it.getId(), it.getOptionId()));
		if (requested == null) {
			return result;
		}
		Map<Long, OptionRow> options = optionsOf(items.values().stream().map(OrderItem::getProductId).distinct().toList());
		for (ExchangeItemRequest r : requested) {
			if (r == null || r.orderItemId() == null) {
				throw ApiException.validation("교환할 품목을 선택해 주세요.", "items", "orderItemId 필수");
			}
			OrderItem it = items.get(r.orderItemId());
			if (it == null) {
				throw ApiException.validation("이 주문의 품목이 아닙니다.", "items", "주문 품목만");
			}
			if (r.newOptionId() == null || r.newOptionId().equals(it.getOptionId())) {
				continue;
			}
			OptionRow opt = options.get(r.newOptionId());
			if (opt == null || !opt.productId().equals(it.getProductId()) || opt.unitPrice() != it.getUnitPrice()) {
				throw ApiException.validation("같은 상품의 같은 가격 옵션으로만 교환할 수 있습니다.", "items", "같은 상품 · 같은 가격");
			}
			if (!opt.onSale()) {
				throw ApiException.conflict("PRODUCT_NOT_ON_SALE", "판매가 종료된 상품은 다른 옵션으로 교환할 수 없습니다.");
			}
			if (opt.stock() < it.getQuantity()) {
				throw ApiException.conflict("OUT_OF_STOCK", "교환할 옵션의 재고가 부족합니다: " + opt.name());
			}
			result.put(it.getId(), opt.optionId());
		}
		return result;
	}

	private List<ItemChoice> choices(Order o) {
		Map<Long, OptionRow> options = optionsOf(o.getItems().stream().map(OrderItem::getProductId).distinct().toList());
		return o.getItems().stream().map(it -> new ItemChoice(it.getId(), it.getProductId(), it.getProductName(), it.getOptionId(),
				it.getOptionName(), it.getUnitPrice(), it.getQuantity(),
				options.values().stream()
						.filter(op -> op.productId().equals(it.getProductId()))
						.filter(op -> op.optionId().equals(it.getOptionId()) || (op.onSale() && op.unitPrice() == it.getUnitPrice()))
						.map(op -> new OptionChoice(op.optionId(), op.name(), op.stock())).toList()))
				.toList();
	}

	private record OptionRow(Long optionId, Long productId, String name, int unitPrice, int stock, boolean onSale) {
	}

	private Map<Long, OptionRow> optionsOf(List<Long> productIds) {
		Map<Long, OptionRow> map = new LinkedHashMap<>();
		if (productIds.isEmpty()) {
			return map;
		}
		jdbc.query("""
				SELECT o.option_id, o.product_id, o.color || ' / ' || o.size AS name, p.price + o.extra_price AS unit_price, o.stock,
				       p.status = 'ON_SALE' AS on_sale
				FROM product_option o JOIN product p ON p.product_id = o.product_id
				WHERE o.product_id IN (:ids) ORDER BY o.option_id
				""", new MapSqlParameterSource("ids", productIds), rs -> {
			map.put(rs.getLong("option_id"), new OptionRow(rs.getLong("option_id"), rs.getLong("product_id"), rs.getString("name"),
					rs.getInt("unit_price"), rs.getInt("stock"), rs.getBoolean("on_sale")));
		});
		return map;
	}

	// ───────────────────────── 관리자 ─────────────────────────

	/** CLM-002: 클레임 목록 (상태 필터, 최신순) */
	@Transactional(readOnly = true)
	public PageResponse<ClaimDto> list(Status status, Integer page, Integer size) {
		MapSqlParameterSource params = new MapSqlParameterSource("status", status == null ? null : status.name());
		String where = status == null ? "" : " WHERE c.status = :status";
		Long total = jdbc.queryForObject("SELECT COUNT(*) FROM order_claim c" + where, params, Long.class);
		PageResponse.Slice slice = PageResponse.Slice.of(page, size, 20, total == null ? 0 : total);
		params.addValue("limit", slice.size()).addValue("offset", slice.offset());
		List<ClaimDto> rows = jdbc.query(SELECT + where + " ORDER BY c.requested_at DESC, c.claim_id DESC LIMIT :limit OFFSET :offset", params,
				(rs, i) -> map(rs));
		return slice.wrap(withItems(rows));
	}

	/** CLM-002 · 003 · 004: 승인 · 거절 · 회수 완료 */
	public ClaimDto process(AuthMember admin, Long claimId, ClaimDtos.ProcessRequest req) {
		if (req == null || req.action() == null) {
			throw ApiException.validation("처리할 작업을 선택해 주세요.", "action", "APPROVE, REJECT, COMPLETE");
		}
		String rejectReason = Rules.trim(req.rejectReason());
		if (req.action() == Action.REJECT && (rejectReason.isEmpty() || rejectReason.length() > MAX_REJECT_REASON)) {
			throw ApiException.validation("거절 사유를 1~" + MAX_REJECT_REASON + "자로 입력해 주세요.", "rejectReason", "필수");
		}
		String orderNo = jdbc.query("SELECT o.order_no FROM order_claim c JOIN orders o ON o.order_id = c.order_id WHERE c.claim_id = :c",
				Map.of("c", claimId), rs -> rs.next() ? rs.getString(1) : null);
		if (orderNo == null) {
			throw ApiException.notFound("CLAIM_NOT_FOUND", "교환 · 반품 신청을 찾을 수 없습니다.");
		}
		Order o = orderRepository.lockByOrderNo(orderNo).orElseThrow();
		ClaimDto before = withItems(jdbc.query(SELECT + " WHERE c.claim_id = :c FOR UPDATE OF c", Map.of("c", claimId), (rs, i) -> map(rs)))
				.get(0);
		Instant now = clock.instant();
		String by = admin.loginId();
		String typeName = before.type() == Type.EXCHANGE ? "교환" : "반품";
		Status next;
		Integer refundAmount = null;
		String message;

		switch (req.action()) {
			case APPROVE -> {
				requireState(before, Status.REQUESTED, o, OrderStatus.CLAIM_REQUESTED);
				o.changeStatus(OrderStatus.RETURNING, by, now);
				next = Status.APPROVED;
				message = typeName + " 신청이 승인되었어요. 상품을 보내 주시면 확인 후 처리해 드릴게요.";
			}
			case REJECT -> {
				requireState(before, Status.REQUESTED, o, OrderStatus.CLAIM_REQUESTED);
				o.changeStatus(OrderStatus.DELIVERED, by, now); // 자동 구매 확정은 남은 기간부터 다시 센다
				next = Status.REJECTED;
				message = typeName + " 신청이 거절되었어요. 사유: " + rejectReason;
			}
			case COMPLETE -> {
				requireState(before, Status.APPROVED, o, OrderStatus.RETURNING);
				if (before.type() == Type.RETURN) {
					orderService.refund(o, by); // 결제 취소 · 재고 · 쿠폰 · 적립금 복구 → REFUNDED
					refundAmount = o.getTotalAmount() - before.returnFee();
					message = "반품이 완료되었어요. 환불 금액: " + String.format("%,d", refundAmount) + "원"
							+ (before.returnFee() > 0 ? " (반품 배송비 " + String.format("%,d", before.returnFee()) + "원 차감)" : "");
				} else {
					Map<Long, Long> newOptions = new HashMap<>();
					before.items().forEach(i -> newOptions.put(i.orderItemId(), i.newOptionId()));
					if (!stockService.tryExchange(o, newOptions, by)) {
						throw ApiException.conflict("OUT_OF_STOCK", "교환할 옵션의 재고가 부족합니다. 재고를 채운 뒤 다시 처리해 주세요.");
					}
					o.setTrackingNo(Order.trackingNoOf(o.getId() * 31 + claimId));
					o.changeStatus(OrderStatus.PREPARING, by, now);
					message = "교환 상품을 다시 보내 드릴게요. 새 운송장: " + o.getTrackingNo();
				}
				next = Status.COMPLETED;
			}
			default -> throw new IllegalStateException();
		}
		jdbc.update("""
				UPDATE order_claim SET status = :s, reject_reason = :r, refund_amount = :amt, processed_by = :by, processed_at = :at
				WHERE claim_id = :c""", new MapSqlParameterSource("s", next.name()).addValue("r", next == Status.REJECTED ? rejectReason : null)
				.addValue("amt", refundAmount).addValue("by", by).addValue("at", Timestamp.from(now)).addValue("c", claimId));
		notificationService.create(o.getMember().getId(), NotificationService.Type.CLAIM, typeName + " 처리 안내", message,
				"/mypage/orders/" + o.getOrderNo());

		ClaimDto after = get(claimId, o);
		audit.record(admin, "CLAIM_" + req.action().name(), TargetType.CLAIM, claimId,
				typeName + " " + switch (req.action()) {
					case APPROVE -> "승인";
					case REJECT -> "거절: " + rejectReason;
					case COMPLETE -> "회수 완료";
				} + " (" + o.getOrderNo() + ")",
				Map.of("status", before.status(), "orderStatus", before.orderStatus()),
				auditAfter(after));
		return after;
	}

	private static Map<String, Object> auditAfter(ClaimDto c) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("status", c.status());
		m.put("orderStatus", c.orderStatus());
		if (c.rejectReason() != null) {
			m.put("rejectReason", c.rejectReason());
		}
		if (c.refundAmount() != null) {
			m.put("refundAmount", c.refundAmount());
			m.put("returnFee", c.returnFee());
		}
		return m;
	}

	private static void requireState(ClaimDto c, Status claimStatus, Order o, OrderStatus orderStatus) {
		if (c.status() != claimStatus || o.getStatus() != orderStatus) {
			throw ApiException.conflict("INVALID_CLAIM_STATUS", "현재 상태(" + c.status() + ")에서는 처리할 수 없습니다.");
		}
	}

	private static ApiException notAllowed(String message) {
		return new ApiException(HttpStatus.CONFLICT, "CLAIM_NOT_ALLOWED", message, List.of());
	}

	// ───────────────────────── 조회 공통 ─────────────────────────

	private static final String SELECT = """
			SELECT c.claim_id, o.order_no, m.login_id, o.status AS order_status, o.total_amount, c.type, c.reason, c.content, c.status,
			       c.reject_reason, c.return_fee, c.refund_amount, c.requested_by, c.requested_at, c.processed_by, c.processed_at
			FROM order_claim c JOIN orders o ON o.order_id = c.order_id JOIN member m ON m.member_id = o.member_id""";

	private boolean exists(Long orderId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM order_claim WHERE order_id = :o)", Map.of("o", orderId),
				Boolean.class));
	}

	private Optional<ClaimDto> findByOrderId(Long orderId) {
		List<ClaimDto> rows = jdbc.query(SELECT + " WHERE c.order_id = :o", Map.of("o", orderId), (rs, i) -> map(rs));
		return withItems(rows).stream().findFirst();
	}

	/** 같은 트랜잭션에서 바뀐 주문 상태(JPA)를 DB에 반영한 뒤 읽는다 */
	private ClaimDto get(Long claimId, Order o) {
		orderRepository.flush();
		List<ClaimDto> rows = jdbc.query(SELECT + " WHERE c.claim_id = :c", Map.of("c", claimId), (rs, i) -> map(rs));
		return withItems(rows).get(0);
	}

	private List<ClaimDto> withItems(List<ClaimDto> claims) {
		if (claims.isEmpty()) {
			return claims;
		}
		Map<Long, List<ClaimItemDto>> items = new HashMap<>();
		jdbc.query("""
				SELECT ci.claim_id, ci.order_item_id, oi.product_name, oi.quantity,
				       ci.old_option_id, oo.color || ' / ' || oo.size AS old_name, ci.new_option_id, nn.color || ' / ' || nn.size AS new_name
				FROM order_claim_item ci
				JOIN order_item oi ON oi.order_item_id = ci.order_item_id
				JOIN product_option oo ON oo.option_id = ci.old_option_id
				JOIN product_option nn ON nn.option_id = ci.new_option_id
				WHERE ci.claim_id IN (:ids) ORDER BY ci.order_item_id
				""", new MapSqlParameterSource("ids", claims.stream().map(ClaimDto::claimId).toList()), rs -> {
			items.computeIfAbsent(rs.getLong("claim_id"), k -> new ArrayList<>())
					.add(new ClaimItemDto(rs.getLong("order_item_id"), rs.getString("product_name"), rs.getInt("quantity"),
							rs.getLong("old_option_id"), rs.getString("old_name"), rs.getLong("new_option_id"), rs.getString("new_name")));
		});
		return claims.stream().map(c -> new ClaimDto(c.claimId(), c.orderNo(), c.memberLoginId(), c.orderStatus(), c.orderTotalAmount(), c.type(),
				c.reason(), c.content(), c.status(), c.rejectReason(), c.returnFee(), c.refundAmount(), c.requestedBy(), c.requestedAt(),
				c.processedBy(), c.processedAt(), items.getOrDefault(c.claimId(), List.of()))).toList();
	}

	private static ClaimDto map(ResultSet rs) throws SQLException {
		return new ClaimDto(rs.getLong("claim_id"), rs.getString("order_no"), rs.getString("login_id"),
				OrderStatus.valueOf(rs.getString("order_status")), rs.getInt("total_amount"), Type.valueOf(rs.getString("type")),
				Reason.valueOf(rs.getString("reason")), rs.getString("content"), Status.valueOf(rs.getString("status")),
				rs.getString("reject_reason"), rs.getInt("return_fee"), (Integer) rs.getObject("refund_amount"), rs.getString("requested_by"),
				instant(rs, "requested_at"), rs.getString("processed_by"), instant(rs, "processed_at"), List.of());
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		OffsetDateTime t = rs.getObject(column, OffsetDateTime.class);
		return t == null ? null : t.toInstant();
	}
}
