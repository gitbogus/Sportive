package com.sportive.inventory;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryHistoryRepository extends JpaRepository<InventoryHistory, Long> {

	List<InventoryHistory> findByOptionIdOrderByIdDesc(Long optionId);
}
