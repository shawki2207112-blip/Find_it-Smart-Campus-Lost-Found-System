package com.findit.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.findit.TestData;
import com.findit.category.Category;
import com.findit.item.Item;
import com.findit.item.ItemStatus;
import com.findit.item.ItemType;
import com.findit.user.RoleName;
import com.findit.user.User;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Tests the Bridge: every score component on its own, then MatchScorer combining them. */
class MatchScoringTest {

    private static final LocalDate TODAY = LocalDate.of(2025, 3, 10);

    private final User owner = TestData.user(1L, "Owner", RoleName.ROLE_STUDENT);
    private final Category electronics = TestData.category(1L, "Electronics");
    private final Category books = TestData.category(2L, "Books");

    @AfterEach
    void restoreDefaultConfig() {
        MatchConfig.INSTANCE.load(MatchConfig.Settings.defaults());
    }

    private Item item(ItemType type, String title, String description, Category category, String location,
                      LocalDate date) {
        return TestData.item(1L, type, title, description, category, location, date, owner, ItemStatus.REPORTED);
    }

    private Item lost(String location, LocalDate date) {
        return item(ItemType.LOST, "Black phone", "cracked screen", electronics, location, date);
    }

    private Item found(String location, LocalDate date) {
        return item(ItemType.FOUND, "Black phone", "cracked screen", electronics, location, date);
    }

    @Test
    void categoryScore_sameCategory_givesFullWeight() {
        Item a = item(ItemType.LOST, "x", "y", electronics, "A", TODAY);
        Item b = item(ItemType.FOUND, "x", "y", electronics, "A", TODAY);

        assertEquals(30, new CategoryScore().score(a, b));
    }

    @Test
    void categoryScore_differentCategory_givesZero() {
        Item a = item(ItemType.LOST, "x", "y", electronics, "A", TODAY);
        Item b = item(ItemType.FOUND, "x", "y", books, "A", TODAY);

        assertEquals(0, new CategoryScore().score(a, b));
    }

    @Test
    void locationScore_equalIgnoringCase_givesFullWeight() {
        assertEquals(25, new LocationScore().score(lost("Main Library", TODAY), found("main library", TODAY)));
    }

    @Test
    void locationScore_containment_givesFifteen() {
        assertEquals(15, new LocationScore().score(lost("Library", TODAY), found("Main Library 2nd floor", TODAY)));
    }

    @Test
    void locationScore_unrelated_givesZero() {
        assertEquals(0, new LocationScore().score(lost("Cafeteria", TODAY), found("Gym", TODAY)));
    }

    @Test
    void keywordScore_identicalText_givesFullWeight() {
        assertEquals(30, new KeywordScore().score(lost("A", TODAY), found("A", TODAY)));
    }

    @Test
    void keywordScore_partialOverlap_isProportional() {
        Item a = item(ItemType.LOST, "red wallet", "leather", electronics, "A", TODAY);
        Item b = item(ItemType.FOUND, "red bag", "leather", electronics, "A", TODAY);

        // tokens {red, wallet, leather} vs {red, bag, leather}: 2 shared / 4 total = 0.5 -> 15 points
        assertEquals(15, new KeywordScore().score(a, b));
    }

    @Test
    void keywordScore_noOverlap_givesZero() {
        Item a = item(ItemType.LOST, "umbrella", "blue", electronics, "A", TODAY);
        Item b = item(ItemType.FOUND, "laptop", "silver", electronics, "A", TODAY);

        assertEquals(0, new KeywordScore().score(a, b));
    }

    @Test
    void dateScore_usesProximityBands() {
        DateScore score = new DateScore();
        Item base = lost("A", TODAY);

        assertEquals(15, score.score(base, found("A", TODAY.plusDays(1))));
        assertEquals(10, score.score(base, found("A", TODAY.minusDays(3))));
        assertEquals(5, score.score(base, found("A", TODAY.plusDays(7))));
        assertEquals(0, score.score(base, found("A", TODAY.plusDays(8))));
    }

    @Test
    void matchScorer_sumsAllComponents() {
        MatchScorer scorer = new MatchScorer(List.of(new CategoryScore(), new LocationScore(),
                new KeywordScore(), new DateScore()));

        assertEquals(100, scorer.score(lost("Library", TODAY), found("library", TODAY)));
    }

    @Test
    void matchScorer_capsTotalAt100_andAcceptsAnyImplementor() {
        MatchScorer scorer = new MatchScorer(List.of((lost, found) -> 70, (lost, found) -> 60));

        assertEquals(100, scorer.score(lost("A", TODAY), found("A", TODAY)));
    }

    @Test
    void textTokenizer_lowercasesAndRemovesStopwords() {
        Set<String> tokens = TextTokenizer.tokens("The BLACK Phone, with a case!");

        assertEquals(Set.of("black", "phone", "case"), tokens);
        assertEquals(0.5, TextTokenizer.jaccard(Set.of("a1", "b1"), Set.of("b1", "c1", "a1", "d1")), 0.0001);
    }

    @Test
    void matchConfig_isSingleton_andLoadedValuesAreUsed() {
        assertSame(MatchConfig.INSTANCE, MatchConfig.valueOf("INSTANCE"));
        MatchConfig.INSTANCE.load(new MatchConfig.Settings(80, 10, 10, 10, 10));

        assertEquals(80, MatchConfig.INSTANCE.getThreshold());
        assertEquals(10, new CategoryScore().score(lost("A", TODAY), found("B", TODAY)));
        assertTrue(MatchConfig.Settings.defaults().threshold() == 60);
    }
}
