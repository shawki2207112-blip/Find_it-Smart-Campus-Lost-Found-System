package com.findit.match;

import com.findit.item.Item;

/**
 * Pattern: Bridge (implementor side) - one independently replaceable part of the match score.
 * {@link MatchScorer} (the abstraction) only knows this interface, so scoring rules can change without touching it.
 */
public interface ScoreComponent {

    /** Returns 0..weight points for how well the lost and found item agree on this aspect. */
    int score(Item lost, Item found);
}
