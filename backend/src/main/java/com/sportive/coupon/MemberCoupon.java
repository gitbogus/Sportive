package com.sportive.coupon;

import com.sportive.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원이 받은 쿠폰. DB 상태는 사용 여부(AVAILABLE/USED)만 두고, 기간 만료는 expiresAt 으로 판단한다. */
@Entity
@Table(name = "member_coupon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberCoupon {

	public enum Status {
		AVAILABLE, USED
	}

	/** 화면·API 에 보여 주는 상태 */
	public enum View {
		AVAILABLE, USED, EXPIRED
	}

	/** 쿠폰을 쓸 수 없는 이유 (미리보기 coupons[].reason) */
	public enum Unusable {
		USED, EXPIRED, NOT_STARTED, STOPPED, MIN_ORDER_AMOUNT
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "member_coupon_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "coupon_id")
	private Coupon coupon;

	@Enumerated(EnumType.STRING)
	private Status status = Status.AVAILABLE;

	private Instant expiresAt;
	private Long usedOrderId;
	private Instant issuedAt;
	private Instant usedAt;

	public MemberCoupon(Member member, Coupon coupon, Instant issuedAt) {
		this.member = member;
		this.coupon = coupon;
		this.issuedAt = issuedAt;
		this.expiresAt = coupon.expiresAtFor(issuedAt);
	}

	public View view(Instant now) {
		if (status == Status.USED) {
			return View.USED;
		}
		return now.isAfter(expiresAt) ? View.EXPIRED : View.AVAILABLE;
	}

	/** BR-012: 쓸 수 있으면 null, 아니면 이유 */
	public Unusable unusableReason(int itemsAmount, Instant now) {
		if (status == Status.USED) {
			return Unusable.USED;
		}
		if (now.isAfter(expiresAt)) {
			return Unusable.EXPIRED;
		}
		if (now.isBefore(coupon.getValidFrom())) {
			return Unusable.NOT_STARTED;
		}
		if (!coupon.isActive()) {
			return Unusable.STOPPED;
		}
		if (itemsAmount < coupon.getMinOrderAmount()) {
			return Unusable.MIN_ORDER_AMOUNT;
		}
		return null;
	}

	/** CPN-007: 결제 성공 트랜잭션에서 호출 */
	void use(Long orderId, Instant at) {
		this.status = Status.USED;
		this.usedOrderId = orderId;
		this.usedAt = at;
	}

	/** CPN-008: 결제된 주문 취소·환불 시 되돌린다. 기간이 지났으면 view() 가 EXPIRED 를 돌려준다. */
	void restore() {
		this.status = Status.AVAILABLE;
		this.usedOrderId = null;
		this.usedAt = null;
	}
}
