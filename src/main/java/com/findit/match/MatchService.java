package com.findit.match;

import com.findit.common.FindItMetrics;
import com.findit.common.ForbiddenException;
import com.findit.common.ResourceNotFoundException;
import com.findit.item.Item;
import com.findit.item.ItemRepository;
import com.findit.item.ItemResponse;
import com.findit.item.ItemStatus;
import com.findit.item.ItemStatusService;
import com.findit.item.ItemType;
import com.findit.notification.NotificationContext;
import com.findit.notification.NotificationService;
import com.findit.notification.NotificationType;
import com.findit.user.User;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds matches for a newly created item: compares it with open items of the opposite type in the same category,
 * persists a {@link MatchSuggestion} when the score reaches the configured threshold, moves both items to MATCHED
 * and notifies both owners.
 */
@Service
@Transactional
public class MatchService {

    private static final Logger log = LoggerFactory.getLogger(MatchService.class);

    private final ItemRepository itemRepository;
    private final MatchSuggestionRepository suggestionRepository;
    private final MatchScorer scorer;
    private final ItemStatusService statusService;
    private final NotificationService notificationService;
    private final FindItMetrics metrics;

    public MatchService(ItemRepository itemRepository, MatchSuggestionRepository suggestionRepository,
                        MatchScorer scorer, ItemStatusService statusService,
                        NotificationService notificationService, FindItMetrics metrics) {
        this.itemRepository = itemRepository;
        this.suggestionRepository = suggestionRepository;
        this.scorer = scorer;
        this.statusService = statusService;
        this.notificationService = notificationService;
        this.metrics = metrics;
    }

    public List<MatchSuggestion> findMatches(Item newItem, User actor) {
        ItemType oppositeType = newItem.getType().opposite();
        List<Item> candidates = itemRepository.findByTypeAndCategoryAndStatusIn(
                oppositeType, newItem.getCategory(), List.of(ItemStatus.REPORTED, ItemStatus.MATCHED));
        List<MatchSuggestion> created = new ArrayList<>();
        for (Item candidate : candidates) {
            if (sameOwner(newItem, candidate)) {
                continue;
            }
            Item lost = newItem.getType() == ItemType.LOST ? newItem : candidate;
            Item found = newItem.getType() == ItemType.FOUND ? newItem : candidate;
            int score = scorer.score(lost, found);
            if (score >= MatchConfig.INSTANCE.getThreshold()) {
                created.add(persistSuggestion(lost, found, score, actor));
            }
        }
        log.info("Item {} produced {} match suggestion(s)", newItem.getId(), created.size());
        return created;
    }

    @Transactional(readOnly = true)
    public boolean hasSuggestions(Item item) {
        return suggestionRepository.existsByLostItemIdOrFoundItemId(item.getId(), item.getId());
    }

    @Transactional(readOnly = true)
    public List<MatchSuggestionResponse> listForUser(User actor) {
        return suggestionRepository
                .findByLostItemOwnerIdOrFoundItemOwnerIdOrderByScoreDesc(actor.getId(), actor.getId()).stream()
                .map(suggestion -> toResponse(suggestion, actor))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MatchSuggestionResponse> listForItem(Long itemId, User actor) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + itemId));
        if (!item.getOwner().getId().equals(actor.getId())) {
            throw new ForbiddenException("You can only view match suggestions for your own items");
        }
        return suggestionRepository.findByLostItemIdOrFoundItemIdOrderByScoreDesc(itemId, itemId).stream()
                .map(suggestion -> toResponse(suggestion, actor))
                .toList();
    }

    private MatchSuggestion persistSuggestion(Item lost, Item found, int score, User actor) {
        MatchSuggestion suggestion = suggestionRepository.save(new MatchSuggestion(lost, found, score));
        metrics.matchFound();
        moveToMatched(lost, actor);
        moveToMatched(found, actor);
        notificationService.notify(NotificationType.MATCH_FOUND, lost.getOwner(),
                NotificationContext.of(lost.getTitle(), "score " + score));
        notificationService.notify(NotificationType.MATCH_FOUND, found.getOwner(),
                NotificationContext.of(found.getTitle(), "score " + score));
        return suggestion;
    }

    private void moveToMatched(Item item, User actor) {
        if (item.getStatus() == ItemStatus.REPORTED) {
            statusService.transition(item, ItemStatus.MATCHED, actor);
        }
    }

    private boolean sameOwner(Item a, Item b) {
        return a.getOwner().getId().equals(b.getOwner().getId());
    }

    private MatchSuggestionResponse toResponse(MatchSuggestion suggestion, User actor) {
        return new MatchSuggestionResponse(suggestion.getId(), suggestion.getScore(),
                view(suggestion.getLostItem(), actor), view(suggestion.getFoundItem(), actor),
                suggestion.getCreatedAt());
    }

    private ItemResponse view(Item item, User actor) {
        return item.getOwner().getId().equals(actor.getId()) ? ItemResponse.full(item) : ItemResponse.restricted(item);
    }
}
