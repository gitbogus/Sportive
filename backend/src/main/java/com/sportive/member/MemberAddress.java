package com.sportive.member;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "member_address")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberAddress {

	@Id
	private Long memberId;

	private String recipient;
	private String phone;
	private String zipcode;
	private String address1;
	private String address2;

	public MemberAddress(Long memberId) {
		this.memberId = memberId;
	}
}
