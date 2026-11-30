package com.findit.admin;

import com.findit.item.ItemRepository;
import com.findit.item.ItemStatus;
import com.findit.item.ItemType;
import com.findit.user.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pattern: Proxy (real subject) - runs the actual database queries behind GET /api/admin/stats. */
@Service("statisticsServiceImpl")
@Transactional(readOnly = true)
public class StatisticsServiceImpl implements StatisticsService {

    private static final int TOP_CATEGORIES = 5;

    private final ItemRepository itemRepository;
    private final UserRepository userRepository;

    public StatisticsServiceImpl(ItemRepository itemRepository, UserRepository userRepository) {
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
    }

    @Override
    public StatsResponse getStats() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (ItemStatus status : ItemStatus.values()) {
            byStatus.put(status.name(), itemRepository.countByStatus(status));
        }
        List<CategoryCount> topLost =
                itemRepository.findTopCategoriesByType(ItemType.LOST, PageRequest.of(0, TOP_CATEGORIES));
        return new StatsResponse(
                itemRepository.countByStatus(ItemStatus.RETURNED),
                topLost,
                itemRepository.countByStatusNot(ItemStatus.RETURNED),
                byStatus,
                userRepository.count());
    }
}
