package com.findit.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.findit.item.ItemRepository;
import com.findit.item.ItemStatus;
import com.findit.item.ItemType;
import com.findit.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

/** Tests the real statistics service and the caching Proxy in front of it. */
class StatisticsServiceTest {

    /** A clock the test can move forward by hand. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2025-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private StatsResponse sampleStats() {
        return new StatsResponse(1, List.of(new CategoryCount("Keys", 2L)), 4, Map.of("REPORTED", 4L), 3);
    }

    @Test
    void impl_collectsCountsFromRepositories() {
        ItemRepository itemRepository = mock(ItemRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(itemRepository.countByStatus(ItemStatus.RETURNED)).thenReturn(3L);
        when(itemRepository.countByStatus(ItemStatus.REPORTED)).thenReturn(5L);
        when(itemRepository.countByStatusNot(ItemStatus.RETURNED)).thenReturn(7L);
        when(itemRepository.findTopCategoriesByType(eq(ItemType.LOST), any(Pageable.class)))
                .thenReturn(List.of(new CategoryCount("Electronics", 4L)));
        when(userRepository.count()).thenReturn(9L);

        StatsResponse stats = new StatisticsServiceImpl(itemRepository, userRepository).getStats();

        assertEquals(3, stats.itemsReturned());
        assertEquals(7, stats.unresolvedItems());
        assertEquals(9, stats.totalUsers());
        assertEquals(5L, stats.itemsByStatus().get("REPORTED"));
        assertEquals("Electronics", stats.mostCommonLostCategories().get(0).category());
    }

    @Test
    void proxy_callsDelegateOnlyOnceWithinTtl() {
        StatisticsService delegate = mock(StatisticsService.class);
        when(delegate.getStats()).thenReturn(sampleStats());
        MutableClock clock = new MutableClock();
        CachedStatisticsServiceProxy proxy =
                new CachedStatisticsServiceProxy(delegate, Duration.ofSeconds(60), clock);

        StatsResponse first = proxy.getStats();
        clock.advance(Duration.ofSeconds(59));
        StatsResponse second = proxy.getStats();

        assertSame(first, second);
        verify(delegate, times(1)).getStats();
    }

    @Test
    void proxy_refreshesAfterTtlExpires() {
        StatisticsService delegate = mock(StatisticsService.class);
        when(delegate.getStats()).thenReturn(sampleStats());
        MutableClock clock = new MutableClock();
        CachedStatisticsServiceProxy proxy =
                new CachedStatisticsServiceProxy(delegate, Duration.ofSeconds(60), clock);

        proxy.getStats();
        clock.advance(Duration.ofSeconds(61));
        proxy.getStats();

        verify(delegate, times(2)).getStats();
    }

    @Test
    void proxy_withZeroTtl_alwaysDelegates() {
        StatisticsService delegate = mock(StatisticsService.class);
        when(delegate.getStats()).thenReturn(sampleStats());
        CachedStatisticsServiceProxy proxy =
                new CachedStatisticsServiceProxy(delegate, Duration.ZERO, new MutableClock());

        proxy.getStats();
        proxy.getStats();

        verify(delegate, times(2)).getStats();
    }
}
