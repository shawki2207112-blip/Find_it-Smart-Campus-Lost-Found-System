package com.findit.match;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Loads the {@link MatchConfig} singleton once from the findit.match.* properties. */
@Component
public class MatchConfigLoader {

    private static final Logger log = LoggerFactory.getLogger(MatchConfigLoader.class);

    public MatchConfigLoader(@Value("${findit.match.threshold:60}") int threshold,
                             @Value("${findit.match.weight.category:30}") int category,
                             @Value("${findit.match.weight.location:25}") int location,
                             @Value("${findit.match.weight.keyword:30}") int keyword,
                             @Value("${findit.match.weight.date:15}") int date) {
        MatchConfig.INSTANCE.load(new MatchConfig.Settings(threshold, category, location, keyword, date));
        log.info("Match config loaded: threshold={}, weights={}/{}/{}/{}", threshold, category, location, keyword, date);
    }
}
