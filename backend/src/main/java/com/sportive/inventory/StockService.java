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

	/**
	 * 교환 회수 완료 (CLM-004): 품목마다 기존 옵션 재고를 복원하고 새 옵션 재고를 차감한다. 같은 옵션이면 재고는 그대로.
	 * 새 옵션 재고가 하나라도 부족하면 아무것도 바꾸지 않고 false. 옵션은 id 오름차순으로 잠근다.
	 */
	public boolean tryExchange(Order order, Map<Long, Long> newOptionByItemId, String by) {
		List<OrderItem> moving = order.getItems().stream()
				.filter(it -> newOptionByItemId.containsKey(it.getId()) && !newOptionByItemId.get(it.getId()).equals(it.getOptionId())).toList();
		if (moving.isEmpty()) {
			return true;
		}
		List<Long> ids = moving.stream().flatMap(it -> java.util.stream.Stream.of(it.getOptionId(), newOptionByItemId.get(it.getId())))
				.distinct().sorted().toList();
		Map<Long, ProductOption> options = optionRepository.lockAll(ids).stream()
				.collect(Collectors.toMap(ProductOption::getId, Function.identity()));
		Map<Long, Integer> need = new java.util.HashMap<>();
		for (OrderItem it : moving) {
			need.merge(newOptionByItemId.get(it.getId()), it.getQuantity(), Integer::sum);
		}
		Map<Long, Integer> back = new java.util.HashMap<>();
		for (OrderItem it : moving) {
			back.merge(it.getOptionId(), it.getQuantity(), Integer::sum);
		}
		for (var e : need.entrySet()) {
			ProductOption o = options.get(e.getKey());
			if (o == null || o.getStock() + back.getOrDefault(e.getKey(), 0) < e.getValue()) {
				return false;
			}
		}
		for (OrderItem it : moving) {
			ProductOption old = options.get(it.getOptionId());
			if (old.getStock() == 0) {
				restockService.onRestocked(old.getId());
			}
			old.setStock(old.getStock() + it.getQuantity());
			historyRepository.save(new InventoryHistory(old.getId(), it.getQuantity(), old.getStock(), InventoryHistory.Type.CANCEL,
					order.getOrderNo(), "교환 회수", by));
		}
		for (OrderItem it : moving) {
			ProductOption fresh = options.get(newOptionByItemId.get(it.getId()));
			fresh.setStock(fresh.getStock() - it.getQuantity());
			historyRepository.save(new InventoryHistory(fresh.getId(), -it.getQuantity(), fresh.getStock(), InventoryHistory.Type.ORDER,
					order.getOrderNo(), "교환 발송", by));
			it.setOptionId(fresh.getId());
			it.setOptionName(fresh.displayName());
		}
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
