package com.sportive.board;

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
import lombok.Setter;

@Entity
@Table(name = "inquiry")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inquiry {

	public enum Type {
		ORDER, DELIVERY, PRODUCT, ETC
	}

	public enum Status {
		WAITING, ANSWERED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "inquiry_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@Enumerated(EnumType.STRING)
	private Type type;

	private String title;
	private String content;
	private String orderNo;
	private String answer;
	private Instant answeredAt;

	@Enumerated(EnumType.STRING)
	private Status status = Status.WAITING;

	private Instant createdAt = Instant.now();

	public Inquiry(Member member, Type type, String title, String content, String orderNo, Instant createdAt) {
		this.member = member;
		this.type = type;
		this.title = title;
		this.content = content;
		this.orderNo = orderNo;
		this.createdAt = createdAt;
	}

	public void answer(String answer, Instant at) {
		this.answer = answer;
		this.answeredAt = at;
		this.status = Status.ANSWERED;
	}
}
