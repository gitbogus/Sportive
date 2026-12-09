package com.sportive.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long> {

	boolean existsByProductCode(String productCode);

	@Query("select distinct p.brand from Product p order by p.brand")
	List<String> findBrands();

	long countByStatus(Product.Status status);
}
