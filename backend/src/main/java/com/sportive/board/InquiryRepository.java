package com.sportive.board;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

	@Query("select i from Inquiry i join fetch i.member where i.member.id = :memberId order by i.createdAt desc")
	List<Inquiry> findMine(@Param("memberId") Long memberId);

	/** 답변 대기 먼저, 그다음 최신순 */
	@Query("""
			select i from Inquiry i join fetch i.member
			where (:type is null or i.type = :type)
			order by case when i.status = com.sportive.board.Inquiry.Status.WAITING then 0 else 1 end, i.createdAt desc
			""")
	List<Inquiry> findForAdmin(@Param("type") Inquiry.Type type);

	long countByStatus(Inquiry.Status status);
}
