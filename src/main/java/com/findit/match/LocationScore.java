package com.findit.match;

import com.findit.item.Item;
import org.springframework.stereotype.Component;

/** Bridge implementor: equal location (ignoring case) = full weight, one containing the other = 60%, else 0. */
@Component
public class LocationScore implements ScoreComponent {

    @Override
    public int score(Item lost, Item found) {
        String a = normalize(lost.getLocation());
        String b = normalize(found.getLocation());
        int weight = MatchConfig.INSTANCE.getLocationWeight();
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        if (a.equals(b)) {
            return weight;
        }
        if (a.contains(b) || b.contains(a)) {
            return (int) Math.round(weight * 0.6);
        }
        return 0;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
