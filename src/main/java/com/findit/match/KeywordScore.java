package com.findit.match;

import com.findit.item.Item;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Bridge implementor: Jaccard overlap of the title+description keywords, scaled to the keyword weight. */
@Component
public class KeywordScore implements ScoreComponent {

    @Override
    public int score(Item lost, Item found) {
        Set<String> lostTokens = TextTokenizer.tokens(lost.getTitle() + " " + lost.getDescription());
        Set<String> foundTokens = TextTokenizer.tokens(found.getTitle() + " " + found.getDescription());
        double similarity = TextTokenizer.jaccard(lostTokens, foundTokens);
        return (int) Math.round(similarity * MatchConfig.INSTANCE.getKeywordWeight());
    }
}
