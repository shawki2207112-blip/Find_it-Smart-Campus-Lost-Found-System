package com.findit.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.findit.TestData;
import com.findit.category.Category;
import com.findit.common.FindItMetrics;
import com.findit.common.ForbiddenException;
import com.findit.item.Item;
import com.findit.item.ItemRepository;
import com.findit.item.ItemStatus;
import com.findit.item.ItemStatusService;
import com.findit.item.ItemType;
import com.findit.notification.NotificationContext;
import com.findit.notification.NotificationService;
import com.findit.notification.NotificationType;
import com.findit.user.RoleName;
import com.findit.user.User;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MatchServiceTest {

    private static final List<ItemStatus> OPEN = List.of(ItemStatus.REPORTED, ItemStatus.MATCHED);

    @Mock
    private ItemRepository itemRepository;
    @Mock
    private MatchSuggestionRepository suggestionRepository;
    @Mock
    private ItemStatusService statusService;
    @Mock
    private NotificationService notificationService;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final User lostOwner = TestData.user(1L, "Lost Owner", RoleName.ROLE_STUDENT);
    private final User finder = TestData.user(2L, "Finder", RoleName.ROLE_STUDENT);
    private final Category category = TestData.category(1L, "Electronics");

    private Item newLost;
    private Item foundCandidate;

    @BeforeEach
    void setUp() {
        newLost = TestData.item(10L, ItemType.LOST, "Phone", "black", category, "Library", LocalDate.now(),
                lostOwner, ItemStatus.REPORTED);
        foundCandidate = TestData.item(20L, ItemType.FOUND, "Phone", "black", category, "Library", LocalDate.now(),
                finder, ItemStatus.REPORTED);
    }

    @AfterEach
    void restoreDefaultConfig() {
        MatchConfig.INSTANCE.load(MatchConfig.Settings.defaults());
    }

    private MatchService serviceScoring(int fixedScore) {
        MatchScorer scorer = new MatchScorer(List.of((lost, found) -> fixedScore));
        return new MatchService(itemRepository, suggestionRepository, scorer, statusService, notificationService,
                new FindItMetrics(registry));
    }

    @Test
    void findMatches_scoreAboveThreshold_persistsSuggestionAndMovesBothItemsToMatched() {
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));
        when(suggestionRepository.save(any(MatchSuggestion.class))).thenAnswer(inv -> inv.getArgument(0));

        List<MatchSuggestion> result = serviceScoring(85).findMatches(newLost, lostOwner);

        assertEquals(1, result.size());
        assertEquals(85, result.get(0).getScore());
        verify(statusService).transition(newLost, ItemStatus.MATCHED, lostOwner);
        verify(statusService).transition(foundCandidate, ItemStatus.MATCHED, lostOwner);
        assertEquals(1.0, registry.counter("findit.matches.found").count());
    }

    @Test
    void findMatches_scoreAboveThreshold_notifiesLostOwnerAndFinder() {
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));
        when(suggestionRepository.save(any(MatchSuggestion.class))).thenAnswer(inv -> inv.getArgument(0));

        serviceScoring(70).findMatches(newLost, lostOwner);

        verify(notificationService).notify(eq(NotificationType.MATCH_FOUND), eq(lostOwner),
                any(NotificationContext.class));
        verify(notificationService).notify(eq(NotificationType.MATCH_FOUND), eq(finder),
                any(NotificationContext.class));
    }

    @Test
    void findMatches_scoreBelowThreshold_persistsNothing() {
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));

        List<MatchSuggestion> result = serviceScoring(59).findMatches(newLost, lostOwner);

        assertTrue(result.isEmpty());
        verify(suggestionRepository, never()).save(any(MatchSuggestion.class));
        verifyNoInteractions(statusService, notificationService);
    }

    @Test
    void findMatches_scoreExactlyAtThreshold_isPersisted() {
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));
        when(suggestionRepository.save(any(MatchSuggestion.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(1, serviceScoring(60).findMatches(newLost, lostOwner).size());
    }

    @Test
    void findMatches_usesConfiguredThreshold() {
        MatchConfig.INSTANCE.load(new MatchConfig.Settings(90, 30, 25, 30, 15));
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));

        assertTrue(serviceScoring(85).findMatches(newLost, lostOwner).isEmpty());
    }

    @Test
    void findMatches_skipsItemsPostedBySameUser() {
        foundCandidate.setOwner(lostOwner);
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));

        assertTrue(serviceScoring(100).findMatches(newLost, lostOwner).isEmpty());
        verify(suggestionRepository, never()).save(any(MatchSuggestion.class));
    }

    @Test
    void findMatches_alreadyMatchedCandidate_isNotTransitionedAgain() {
        foundCandidate.setStatus(ItemStatus.MATCHED);
        when(itemRepository.findByTypeAndCategoryAndStatusIn(ItemType.FOUND, category, OPEN))
                .thenReturn(List.of(foundCandidate));
        when(suggestionRepository.save(any(MatchSuggestion.class))).thenAnswer(inv -> inv.getArgument(0));

        serviceScoring(90).findMatches(newLost, lostOwner);

        verify(statusService).transition(newLost, ItemStatus.MATCHED, lostOwner);
        verify(statusService, never()).transition(foundCandidate, ItemStatus.MATCHED, lostOwner);
    }

    @Test
    void listForItem_byNonOwner_throwsForbidden() {
        when(itemRepository.findById(10L)).thenReturn(Optional.of(newLost));

        assertThrows(ForbiddenException.class, () -> serviceScoring(80).listForItem(10L, finder));
    }

    @Test
    void listForUser_showsOwnItemInFullAndCounterpartRestricted() {
        MatchSuggestion suggestion = new MatchSuggestion(newLost, foundCandidate, 88);
        when(suggestionRepository.findByLostItemOwnerIdOrFoundItemOwnerIdOrderByScoreDesc(1L, 1L))
                .thenReturn(List.of(suggestion));

        List<MatchSuggestionResponse> result = serviceScoring(80).listForUser(lostOwner);

        assertEquals(1, result.size());
        assertNotNull(result.get(0).lostItem().description());
        assertNull(result.get(0).foundItem().description());
        assertEquals(88, result.get(0).score());
    }
}
