package com.findit.match;

import com.findit.item.Item;
import org.springframework.stereotype.Component;

/** Bridge implementor: full weight when both items are in the same category. */
@Component
public class CategoryScore implements ScoreComponent {

    @Override
    public int score(Item lost, Item found) {
        boolean sameCategory = lost.getCategory() != null && found.getCategory() != null
                && lost.getCategory().getId() != null
                && lost.getCategory().getId().equals(found.getCategory().getId());
        return sameCategory ? MatchConfig.INSTANCE.getCategoryWeight() : 0;
    }
}
