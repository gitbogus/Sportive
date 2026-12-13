package com.sportive.inventory;

import com.sportive.order.Order;
import com.sportive.order.OrderItem;
import com.sportive.product.ProductOption;
import com.sportive.product.ProductOptionRepository;
import com.sportive.restock.RestockService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 재고 차감·복원 (BR-001). 호출하는 쪽의 트랜잭션 안에서만 동작한다.
 * 옵션 행은 option_id 오름차순으로 잠가 교착을 피한다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

	private final ProductOptionRepository optionRepository;
	private final InventoryHistoryRepository historyRepository;
	private final RestockService restockService;

	public StockService(ProductOptionRepository optionRepository, InventoryHistoryRepository historyRepository, RestockService restockService) {
		this.optionRepository = optionRepository;
		this.historyRepository = historyRepository;
		this.restockService = restockService;
	}

	private Map<Long, ProductOption> lock(Order order) {
		List<Long> ids = order.getItems().stream().map(OrderItem::getOptionId).distinct().sorted().toList();
		return optionRepository.lockAll(ids).stream().collect(Collectors.toMap(ProductOption::getId, Function.identity()));
	}

	/** 모든 품목의 재고가 충분하면 차감하고 true, 하나라도 부족하면 아무것도 바꾸지 않고 false */
	public boolean tryDeduct(Order order, String by) {
		Map<Long, ProductOption> options = lock(order);
		for (OrderItem it : order.getItems()) {
			ProductOption o = options.get(it.getOptionId());
			if (o == null || o.getStock() < it.getQuantity()) {
				return false;
			}
		}
		order.getItems().stream().sorted((a, b) -> Long.compare(a.getOptionId(), b.getOptionId())).forEach(it -> {
			ProductOption o = options.get(it.getOptionId());
			o.setStock(o.getStock() - it.getQuantity());
			o.getProduct().setSalesCount(o.getProduct().getSalesCount() + it.getQuantity());
			historyRepository.save(new InventoryHistory(o.getId(), -it.getQuantity(), o.getStock(), InventoryHistory.Type.ORDER,
					order.getOrderNo(), null, by));
		});
		return true;
	}

	/** 환불 시 재고 복원. 품절이던 옵션이 다시 생기면 재입고 알림 (RST-002) */
	public void restore(Order order, String by) {
		Map<Long, ProductOption> options = lock(order);
		order.getItems().stream().sorted((a, b) -> Long.compare(a.getOptionId(), b.getOptionId())).forEach(it -> {
			ProductOption o = options.get(it.getOptionId());
			if (o.getStock() == 0 && it.getQuantity() > 0) {
				restockService.onRestocked(o.getId());
			}
			o.setStock(o.getStock() + it.getQuantity());
			o.getProduct().setSalesCount(Math.max(0, o.getProduct().getSalesCount() - it.getQuantity()));
			historyRepository.save(new InventoryHistory(o.getId(), it.getQuantity(), o.getStock(), InventoryHistory.Type.CANCEL,
					order.getOrderNo(), null, by));
		});
	}
}
