package com.sportive.coupon;

import com.sportive.common.Rules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 쿠폰 정의 (CPN-001). 발급된 뒤에는 할인 조건을 바꾸지 않는다 (이름·상태만 변경). */
@Entity
@Table(name = "coupon")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coupon {

	public enum DiscountType {
		FIXED, PERCENT
	}

	public enum IssueType {
		ADMIN, CODE, SIGNUP
	}

	public enum Status {
		ACTIVE, STOPPED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "coupon_id")
	private Long id;

	private String name;
	private String code;

	@Enumerated(EnumType.STRING)
	private DiscountType discountType;

	private int discountValue;
	private Integer maxDiscount;
	private int minOrderAmount;
	private Instant validFrom;
	private Instant validTo;
	private Integer validDays;

	@Enumerated(EnumType.STRING)
	private IssueType issueType;

	private Integer totalQuantity;
	private int issuedCount;

	@Enumerated(EnumType.STRING)
	private Status status = Status.ACTIVE;

	private String createdBy;
	private Instant createdAt = Instant.now();

	public Coupon(String name, String code, DiscountType discountType, int discountValue, Integer maxDiscount, int minOrderAmount,
			LocalDate validFrom, LocalDate validTo, Integer validDays, IssueType issueType, Integer totalQuantity, String createdBy) {
		this.name = name;
		this.code = code;
		this.discountType = discountType;
		this.discountValue = discountValue;
		this.maxDiscount = maxDiscount;
		this.minOrderAmount = minOrderAmount;
		this.validFrom = Rules.startOfDay(validFrom);
		this.validTo = Rules.endOfDay(validTo);
		this.validDays = validDays;
		this.issueType = issueType;
		this.totalQuantity = totalQuantity;
		this.createdBy = createdBy;
	}

	/**
	 * BR-011: 정액은 할인값, 정률은 상품 합계 × 할인율(원 단위 버림)을 최대 할인 금액까지.
	 * 어느 경우든 상품 합계를 넘지 않는다.
	 */
	public int discountFor(int itemsAmount) {
		if (itemsAmount <= 0) {
			return 0;
		}
		long d = discountType == DiscountType.FIXED ? discountValue : (long) itemsAmount * discountValue / 100;
		if (discountType == DiscountType.PERCENT && maxDiscount != null) {
			d = Math.min(d, maxDiscount);
		}
		return (int) Math.min(d, itemsAmount);
	}

	/** 회원 쿠폰의 만료 시각: 쿠폰 사용 기간 종료일, 발급일로부터 N일(서울 기준 그날 23:59:59)이 있으면 둘 중 빠른 쪽 */
	public Instant expiresAtFor(Instant issuedAt) {
		if (validDays == null) {
			return validTo;
		}
		Instant byDays = Rules.endOfDay(LocalDate.ofInstant(issuedAt, Rules.SEOUL).plusDays(validDays));
		return byDays.isBefore(validTo) ? byDays : validTo;
	}

	public boolean isActive() {
		return status == Status.ACTIVE;
	}

	public boolean soldOut() {
		return totalQuantity != null && issuedCount >= totalQuantity;
	}

	public Integer remaining() {
		return totalQuantity == null ? null : Math.max(0, totalQuantity - issuedCount);
	}

	public LocalDate validFromDate() {
		return LocalDate.ofInstant(validFrom, Rules.SEOUL);
	}

	public LocalDate validToDate() {
		return LocalDate.ofInstant(validTo, Rules.SEOUL);
	}
}
