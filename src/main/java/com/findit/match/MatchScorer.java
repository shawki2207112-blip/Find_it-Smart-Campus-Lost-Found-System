package com.findit.match;

import com.findit.item.Item;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Pattern: Bridge (abstraction side) - MatchScorer delegates to interchangeable {@link ScoreComponent} implementors
 * (category, location, keyword, date) so the scoring rules and the way scores are combined vary independently.
 * The total is the sum of the components, capped at 100.
 */
@Component
public class MatchScorer {

    private static final int MAX_SCORE = 100;

    private final List<ScoreComponent> components;

    public MatchScorer(List<ScoreComponent> components) {
        this.components = List.copyOf(components);
    }

    public int score(Item lost, Item found) {
        int total = components.stream().mapToInt(component -> component.score(lost, found)).sum();
        return Math.min(total, MAX_SCORE);
    }
}
