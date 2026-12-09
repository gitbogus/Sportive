package com.sportive.common;

import java.util.List;

/** 프론트엔드 Page&lt;T&gt; 형식: { content, page: { number, size, totalElements, totalPages } } (page는 0부터) */
public record PageResponse<T>(List<T> content, PageInfo page) {

	public record PageInfo(int number, int size, long totalElements, int totalPages) {
	}

	/** 요청한 페이지를 범위 안으로 보정한다 (마지막 페이지를 넘으면 마지막 페이지). */
	public record Slice(int number, int size, long totalElements, int totalPages) {
		public static Slice of(Integer page, Integer size, int defaultSize, long total) {
			int s = Math.min(Math.max(size == null ? defaultSize : size, 1), 100);
			int totalPages = (int) Math.max(1, (total + s - 1) / s);
			int p = Math.min(Math.max(page == null ? 0 : page, 0), totalPages - 1);
			return new Slice(p, s, total, totalPages);
		}

		public long offset() {
			return (long) number * size;
		}

		public <T> PageResponse<T> wrap(List<T> content) {
			return new PageResponse<>(content, new PageInfo(number, size, totalElements, totalPages));
		}
	}
}
