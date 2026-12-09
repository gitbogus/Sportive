package com.sportive.board;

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

@Entity
@Table(name = "notice")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "notice_id")
	private Long id;

	private String title;
	private String content;

	@Column(name = "is_pinned")
	private boolean pinned;

	private Instant createdAt = Instant.now();

	public Notice(String title, String content, boolean pinned, Instant createdAt) {
		this.title = title;
		this.content = content;
		this.pinned = pinned;
		this.createdAt = createdAt;
	}
}
