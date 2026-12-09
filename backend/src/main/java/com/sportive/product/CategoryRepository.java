package com.sportive.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

	List<Category> findAllByOrderByDepthAscSortOrderAsc();

	List<Category> findByParentId(Long parentId);
}
