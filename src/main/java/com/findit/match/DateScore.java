package com.findit.match;

import com.findit.item.Item;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** Bridge implementor: within 1 day = full weight, within 3 days = 2/3, within 7 days = 1/3, otherwise 0. */
@Component
public class DateScore implements ScoreComponent {

    @Override
    public int score(Item lost, Item found) {
        if (lost.getEventDate() == null || found.getEventDate() == null) {
            return 0;
        }
        long days = Math.abs(ChronoUnit.DAYS.between(lost.getEventDate(), found.getEventDate()));
        int weight = MatchConfig.INSTANCE.getDateWeight();
        if (days <= 1) {
            return weight;
        }
        if (days <= 3) {
            return (int) Math.round(weight * 2.0 / 3.0);
        }
        if (days <= 7) {
            return (int) Math.round(weight / 3.0);
        }
        return 0;
    }
}
