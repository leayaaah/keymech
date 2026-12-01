package vn.edu.iuh.keymech.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RevenueReportResponse(LocalDate startDate, LocalDate endDate,
                                    List<DailyRevenue> daily, List<CategoryRevenue> categories) {
    public enum Period { TODAY, MONTH }

    public record DailyRevenue(LocalDate date, BigDecimal revenue, long orderCount) {}

    public record CategoryRevenue(Long categoryId, String categoryName, BigDecimal revenue) {}
}
