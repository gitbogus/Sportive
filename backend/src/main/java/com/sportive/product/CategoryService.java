package com.sportive.product;

import com.sportive.product.ProductDtos.CategoryDto;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CategoryService {

	private final CategoryRepository categoryRepository;

	public CategoryService(CategoryRepository categoryRepository) {
		this.categoryRepository = categoryRepository;
	}

	public List<CategoryDto> tree() {
		List<Category> all = categoryRepository.findAllByOrderByDepthAscSortOrderAsc();
		List<CategoryDto> roots = new ArrayList<>();
		for (Category root : all) {
			if (root.getParentId() != null) {
				continue;
			}
			List<CategoryDto> children = all.stream()
					.filter(c -> root.getId().equals(c.getParentId()))
					.map(c -> new CategoryDto(c.getId(), c.getParentId(), c.getName(), c.getDepth(), null))
					.toList();
			roots.add(new CategoryDto(root.getId(), null, root.getName(), root.getDepth(), children));
		}
		return roots;
	}

	public Optional<Category> find(Long id) {
		return id == null ? Optional.empty() : categoryRepository.findById(id);
	}

	/** PRD-004: 대분류를 고르면 하위 카테고리 상품까지 포함한다. 없는 카테고리면 빈 목록. */
	public List<Long> withDescendants(Long id) {
		return find(id).map(c -> {
			List<Long> ids = new ArrayList<>();
			ids.add(c.getId());
			categoryRepository.findByParentId(c.getId()).forEach(x -> ids.add(x.getId()));
			return ids;
		}).orElse(List.of());
	}
}
