package com.sportive.review;

import com.sportive.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "review")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "review_id")
	private Long id;

	private Long productId;
	private Long orderItemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	private int rating;
	private String content;

	@Column(name = "is_hidden")
	private boolean hidden;

	private Instant createdAt = Instant.now();
	private Instant updatedAt = Instant.now();

	public Review(Long productId, Long orderItemId, Member member, int rating, String content, Instant createdAt) {
		this.productId = productId;
		this.orderItemId = orderItemId;
		this.member = member;
		this.rating = rating;
		this.content = content;
		this.createdAt = createdAt;
		this.updatedAt = createdAt;
	}

	@PreUpdate
	void touch() {
		updatedAt = Instant.now();
	}
}
