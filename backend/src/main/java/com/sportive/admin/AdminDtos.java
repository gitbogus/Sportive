package com.sportive.admin;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.sportive.inventory.InventoryHistory;
import com.sportive.member.Member;
import com.sportive.member.MemberDtos.MemberDto;
import com.sportive.order.OrderDtos.OrderDto;
import com.sportive.product.Product;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class AdminDtos {

	private AdminDtos() {
	}

	public record DailySales(LocalDate date, int orderCount, long sales, long refund) {
	}

	public record MonthlySales(String month, int orderCount, long sales, long refund) {
	}

	public record LowStock(Long optionId, Long productId, String productName, String optionName, int stock) {
	}

	public record Dashboard(long productCount, long onSaleCount, long memberCount, long newMembersToday, long ordersToday, long salesToday,
			List<OrderDto> recentOrders, List<LowStock> lowStock, long lowStockCount, List<DailySales> daily, long pendingShipments,
			long waitingInquiries) {
	}

	public record InventoryRow(Long optionId, Long productId, String productCode, String productName, String size, String color, int stock,
			Product.Status status, int restockWaiting) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record InventoryHistoryDto(Long historyId, Long optionId, int changeQty, int afterQty, InventoryHistory.Type type, String orderNo,
			String reason, String createdBy, Instant createdAt) {
		public static InventoryHistoryDto from(InventoryHistory h) {
			return new InventoryHistoryDto(h.getId(), h.getOptionId(), h.getChangeQty(), h.getAfterQty(), h.getType(), h.getOrderNo(),
					h.getReason(), h.getCreatedBy(), h.getCreatedAt());
		}
	}

	public record MemberRow(@JsonUnwrapped MemberDto member, int orderCount, long totalPaid) {
	}

	public record TopProduct(Long productId, String productName, long quantity, long amount) {
	}

	public record CategorySales(Long categoryId, String name, long quantity, long amount) {
	}

	public record Sales(List<DailySales> daily, List<MonthlySales> monthly, List<TopProduct> topProducts, List<CategorySales> byCategory) {
	}

	public record CreateProductRequest(String name, String productCode, String brand, Long categoryId, Integer price, String description,
			Product.Status status, List<OptionInput> options) {
		public record OptionInput(String size, String color, Integer stock) {
		}
	}

	public record ProductStatusRequest(Product.Status status) {
	}

	public record AdjustStockRequest(Integer quantity, String reason) {
	}

	public record MemberStatusRequest(Member.Status status) {
	}
}
