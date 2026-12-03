package com.findit.item;

import com.findit.category.Category;
import com.findit.category.CategoryRepository;
import com.findit.claim.ClaimRepository;
import com.findit.common.ConflictException;
import com.findit.common.FindItMetrics;
import com.findit.common.ForbiddenException;
import com.findit.common.ResourceNotFoundException;
import com.findit.match.MatchService;
import com.findit.match.MatchSuggestionRepository;
import com.findit.user.RoleName;
import com.findit.user.User;
import java.util.EnumSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Item CRUD with ownership checks, role-aware search and match triggering on creation. */
@Service
@Transactional
public class ItemService {

    private static final Logger log = LoggerFactory.getLogger(ItemService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final ItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final ItemStatusService statusService;
    private final ItemStatusHistoryRepository historyRepository;
    private final MatchService matchService;
    private final MatchSuggestionRepository matchRepository;
    private final ClaimRepository claimRepository;
    private final FindItMetrics metrics;

    public ItemService(ItemRepository itemRepository, CategoryRepository categoryRepository,
                       ItemStatusService statusService, ItemStatusHistoryRepository historyRepository,
                       MatchService matchService, MatchSuggestionRepository matchRepository,
                       ClaimRepository claimRepository, FindItMetrics metrics) {
        this.itemRepository = itemRepository;
        this.categoryRepository = categoryRepository;
        this.statusService = statusService;
        this.historyRepository = historyRepository;
        this.matchService = matchService;
        this.matchRepository = matchRepository;
        this.claimRepository = claimRepository;
        this.metrics = metrics;
    }

    public ItemResponse create(ItemRequest request, User actor) {
        Item item = new Item();
        item.setType(request.type());
        item.setStatus(ItemStatus.REPORTED);
        item.setOwner(actor);
        applyFields(item, request);
        Item saved = itemRepository.save(item);
        statusService.recordInitial(saved, actor);
        metrics.itemCreated(saved.getType());
        log.info("Item {} ({}) created by user {}", saved.getId(), saved.getType(), actor.getId());
        matchService.findMatches(saved, actor);
        return ItemResponse.full(saved);
    }

    @Transactional(readOnly = true)
    public ItemResponse get(Long id, User actor) {
        return toResponse(find(id), actor);
    }

    public ItemResponse update(Long id, ItemRequest request, User actor) {
        Item item = find(id);
        if (!isOwner(item, actor)) {
            throw new ForbiddenException("Only the owner can edit this item");
        }
        if (!EnumSet.of(ItemStatus.REPORTED, ItemStatus.MATCHED).contains(item.getStatus())) {
            throw new ConflictException("Item can no longer be edited in status " + item.getStatus());
        }
        applyFields(item, request);
        return ItemResponse.full(itemRepository.save(item));
    }

    public void delete(Long id, User actor) {
        Item item = find(id);
        if (!isOwner(item, actor) && !actor.hasRole(RoleName.ROLE_ADMIN)) {
            throw new ForbiddenException("Only the owner or an admin can delete this item");
        }
        matchRepository.deleteByItemId(id);
        claimRepository.deleteByItemId(id);
        historyRepository.deleteByItemId(id);
        itemRepository.delete(item);
        log.info("Item {} deleted by user {}", id, actor.getId());
    }

    @Transactional(readOnly = true)
    public Page<ItemResponse> search(ItemSearchCriteria criteria, Pageable pageable, User actor) {
        Specification<Item> spec = Specification
                .where(ItemSpecifications.categoryNameEquals(criteria.category()))
                .and(ItemSpecifications.locationContains(criteria.location()))
                .and(ItemSpecifications.hasType(criteria.type()))
                .and(ItemSpecifications.hasStatus(criteria.status()))
                .and(ItemSpecifications.eventDateFrom(criteria.fromDate()))
                .and(ItemSpecifications.eventDateTo(criteria.toDate()))
                .and(ItemSpecifications.visibleTo(actor));
        Pageable capped = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_PAGE_SIZE), pageable.getSort());
        return itemRepository.findAll(spec, capped).map(item -> toResponse(item, actor));
    }

    @Transactional(readOnly = true)
    public List<ItemResponse> listOwn(User actor) {
        return itemRepository.findByOwnerIdOrderByCreatedAtDesc(actor.getId()).stream()
                .map(ItemResponse::full)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ItemStatusHistoryResponse> history(Long id) {
        find(id);
        return historyRepository.findByItemIdOrderByChangedAtAscIdAsc(id).stream()
                .map(ItemStatusHistoryResponse::from)
                .toList();
    }

    /** Latest open items without sensitive fields, for the public landing page. */
    @Transactional(readOnly = true)
    public List<ItemResponse> recentPublic() {
        return itemRepository.findTop6ByStatusInOrderByCreatedAtDesc(
                        EnumSet.of(ItemStatus.REPORTED, ItemStatus.MATCHED)).stream()
                .map(ItemResponse::restricted)
                .toList();
    }

    private void applyFields(Item item, ItemRequest request) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.categoryId()));
        item.setTitle(request.title().trim());
        item.setDescription(request.description().trim());
        item.setCategory(category);
        item.setLocation(request.location().trim());
        item.setEventDate(request.eventDate());
        item.setPhotoRef(request.photoRef());
    }

    private Item find(Long id) {
        return itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
    }

    private boolean isOwner(Item item, User actor) {
        return item.getOwner().getId().equals(actor.getId());
    }

    private ItemResponse toResponse(Item item, User actor) {
        boolean full = isOwner(item, actor)
                || actor.hasRole(RoleName.ROLE_ADMIN)
                || (actor.hasRole(RoleName.ROLE_SECURITY_STAFF) && item.getType() == ItemType.FOUND);
        return full ? ItemResponse.full(item) : ItemResponse.restricted(item);
    }
}
