package com.sportive.order;

import com.sportive.common.Rules;
import com.sportive.member.Member;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

	private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(Rules.SEOUL);

	/** 주문번호에 id를 쓰기 위해 INSERT 전에 시퀀스(orders_order_id_seq)에서 id를 받아 넣는다. */
	@Id
	@Column(name = "order_id")
	private Long id;

	private String orderNo;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@Enumerated(EnumType.STRING)
	private OrderStatus status = OrderStatus.ORDERED;

	private int itemsAmount;
	private int shippingFee;
	private int totalAmount;
	private String receiverName;
	private String receiverPhone;
	private String shippingAddress;
	private String trackingNo;
	/** 장바구니에서 만든 주문이면 결제 성공 시 해당 옵션을 장바구니에서 지운다 */
	private boolean fromCart;
	/** 자동화 테스트 계정(e2e_)의 주문 — 매출 집계 제외 */
	@Column(name = "is_test")
	private boolean test;
	private Instant orderedAt = Instant.now();

	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
	@OrderBy("id")
	private List<OrderItem> items = new ArrayList<>();

	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
	@OrderBy("id")
	private List<OrderStatusHistory> history = new ArrayList<>();

	public Order(Long id, Member member, String receiverName, String receiverPhone, String shippingAddress, boolean fromCart,
			Instant orderedAt) {
		this.id = id;
		this.orderNo = "ORD-" + YMD.format(orderedAt) + "-" + String.format("%06d", id);
		this.member = member;
		this.receiverName = receiverName;
		this.receiverPhone = receiverPhone;
		this.shippingAddress = shippingAddress;
		this.fromCart = fromCart;
		this.test = member.getLoginId().startsWith("e2e_");
		this.orderedAt = orderedAt;
		this.history.add(new OrderStatusHistory(this, null, OrderStatus.ORDERED, member.getLoginId(), orderedAt));
	}

	public void addItem(OrderItem item) {
		item.setOrder(this);
		items.add(item);
	}

	/** 금액은 항상 서버가 계산한다 (PAY-007) */
	public void calculateAmounts() {
		itemsAmount = items.stream().mapToInt(OrderItem::getLineAmount).sum();
		shippingFee = Rules.shippingFee(itemsAmount);
		totalAmount = itemsAmount + shippingFee;
	}

	public void changeStatus(OrderStatus to, String changedBy) {
		changeStatus(to, changedBy, Instant.now());
	}

	public void changeStatus(OrderStatus to, String changedBy, Instant at) {
		history.add(new OrderStatusHistory(this, status, to, changedBy, at));
		status = to;
	}

	public static String trackingNoOf(long seq) {
		String n = String.valueOf(1_000_000_000L + seq * 7919);
		return "SPT" + n.substring(Math.max(0, n.length() - 10));
	}
}
