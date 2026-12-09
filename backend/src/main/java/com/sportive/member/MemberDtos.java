package com.sportive.member;

import java.time.Instant;

public final class MemberDtos {

	private MemberDtos() {
	}

	public record MemberDto(Long memberId, String loginId, String name, String email, String phone, Member.Role role,
			Member.Status status, Instant createdAt) {
		public static MemberDto from(Member m) {
			return new MemberDto(m.getId(), m.getLoginId(), m.getName(), m.getEmail(), m.getPhone(), m.getRole(), m.getStatus(),
					m.getCreatedAt());
		}
	}

	public record AddressDto(String recipient, String phone, String zipcode, String address1, String address2) {
		public static AddressDto from(MemberAddress a) {
			return new AddressDto(a.getRecipient(), a.getPhone(), a.getZipcode(), a.getAddress1(), a.getAddress2());
		}
	}

	public record LoginRequest(String loginId, String password) {
	}

	public record LoginResponse(String accessToken, MemberDto member) {
	}

	public record SignupRequest(String loginId, String password, String name, String email, String phone) {
	}

	public record UpdateMeRequest(String name, String phone, AddressDto address) {
	}

	public record PasswordRequest(String current, String next) {
	}

	public record AvailabilityResponse(boolean available) {
	}
}
