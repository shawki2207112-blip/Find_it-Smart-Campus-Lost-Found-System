package com.findit.admin;

import java.util.List;
import java.util.Map;

public record StatsResponse(long itemsReturned, List<CategoryCount> mostCommonLostCategories, long unresolvedItems,
                            Map<String, Long> itemsByStatus, long totalUsers) {
}
