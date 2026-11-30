package com.findit.admin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Pattern: Proxy - stands in for {@link StatisticsServiceImpl}, keeps the last result for a short time (60 seconds by
 * default) in its own tiny cache and only calls the real service on a miss. Statistics need several count queries,
 * and the admin dashboard may poll them often. This is the bean the controller receives (@Primary).
 */
@Service
@Primary
public class CachedStatisticsServiceProxy implements StatisticsService {

    private final StatisticsService delegate;
    private final Duration ttl;
    private final Clock clock;

    private StatsResponse cached;
    private Instant expiresAt = Instant.MIN;

    @Autowired
    public CachedStatisticsServiceProxy(@Qualifier("statisticsServiceImpl") StatisticsService delegate,
                                        @Value("${findit.stats.cache-ttl-seconds:60}") long ttlSeconds) {
        this(delegate, Duration.ofSeconds(ttlSeconds), Clock.systemUTC());
    }

    public CachedStatisticsServiceProxy(StatisticsService delegate, Duration ttl, Clock clock) {
        this.delegate = delegate;
        this.ttl = ttl;
        this.clock = clock;
    }

    @Override
    public synchronized StatsResponse getStats() {
        Instant now = clock.instant();
        if (cached == null || !now.isBefore(expiresAt)) {
            cached = delegate.getStats();
            expiresAt = now.plus(ttl);
        }
        return cached;
    }
}
