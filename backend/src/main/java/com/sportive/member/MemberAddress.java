package com.sportive.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 회원 배송지 — 회원당 최대 10개, 기본 배송지 1개 (UX-005) */
@Entity
@Table(name = "member_address")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberAddress {

	public static final String DEFAULT_ALIAS = "기본 배송지";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "address_id")
	private Long id;

	private Long memberId;
	private String alias;
	private String recipient;
	private String phone;
	private String zipcode;
	private String address1;
	private String address2;

	@Column(name = "is_default")
	private boolean defaultAddress;

	private Instant createdAt = Instant.now();

	public MemberAddress(Long memberId, String alias, boolean defaultAddress) {
		this.memberId = memberId;
		this.alias = alias;
		this.defaultAddress = defaultAddress;
	}
}
