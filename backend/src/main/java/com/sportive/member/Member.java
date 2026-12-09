package com.sportive.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "member")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

	public enum Role {
		USER, ADMIN
	}

	public enum Status {
		ACTIVE, SUSPENDED, WITHDRAWN
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "member_id")
	private Long id;

	private String loginId;
	private String passwordHash;
	private String name;
	private String email;
	private String phone;

	@Enumerated(EnumType.STRING)
	private Role role = Role.USER;

	@Enumerated(EnumType.STRING)
	private Status status = Status.ACTIVE;

	private int failCount;
	private Instant lockedUntil;
	private Instant createdAt = Instant.now();
	private Instant updatedAt = Instant.now();

	public Member(String loginId, String passwordHash, String name, String email, String phone, Role role) {
		this.loginId = loginId;
		this.passwordHash = passwordHash;
		this.name = name;
		this.email = email;
		this.phone = phone;
		this.role = role;
	}

	public boolean isAdmin() {
		return role == Role.ADMIN;
	}

	@PreUpdate
	void touch() {
		updatedAt = Instant.now();
	}
}
