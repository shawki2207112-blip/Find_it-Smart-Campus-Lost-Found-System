package com.findit.admin;

/**
 * Pattern: Proxy (subject interface) - implemented both by the real {@link StatisticsServiceImpl} and by the
 * {@link CachedStatisticsServiceProxy}, so callers cannot tell which one they use.
 */
public interface StatisticsService {

    StatsResponse getStats();
}
