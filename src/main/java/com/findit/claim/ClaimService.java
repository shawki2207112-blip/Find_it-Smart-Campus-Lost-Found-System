package com.findit.claim;

import com.findit.common.BadRequestException;
import com.findit.common.ConflictException;
import com.findit.common.FindItMetrics;
import com.findit.common.ForbiddenException;
import com.findit.common.ResourceNotFoundException;
import com.findit.item.Item;
import com.findit.item.ItemRepository;
import com.findit.item.ItemStatus;
import com.findit.item.ItemStatusService;
import com.findit.item.ItemType;
import com.findit.match.MatchService;
import com.findit.notification.NotificationContext;
import com.findit.notification.NotificationService;
import com.findit.notification.NotificationType;
import com.findit.user.RoleName;
import com.findit.user.User;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Claim submission by students and verification by security staff. Item status changes always go through
 * {@link ItemStatusService}, so an invalid step surfaces as HTTP 409.
 */
@Service
@Transactional
public class ClaimService {

    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);

    private final ClaimRepository claimRepository;
    private final ItemRepository itemRepository;
    private final ItemStatusService statusService;
    private final MatchService matchService;
    private final NotificationService notificationService;
    private final FindItMetrics metrics;

    public ClaimService(ClaimRepository claimRepository, ItemRepository itemRepository,
                        ItemStatusService statusService, MatchService matchService,
                        NotificationService notificationService, FindItMetrics metrics) {
        this.claimRepository = claimRepository;
        this.itemRepository = itemRepository;
        this.statusService = statusService;
        this.matchService = matchService;
        this.notificationService = notificationService;
        this.metrics = metrics;
    }

    public ClaimResponse submit(ClaimRequest request, User actor) {
        Item item = itemRepository.findById(request.itemId())
                .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + request.itemId()));
        if (item.getType() != ItemType.FOUND) {
            throw new BadRequestException("Claims can only be submitted on FOUND items");
        }
        if (item.getOwner().getId().equals(actor.getId())) {
            throw new ForbiddenException("You cannot claim an item you posted yourself");
        }
        if (claimRepository.existsByItemAndClaimantAndStatus(item, actor, ClaimStatus.PENDING)) {
            throw new ConflictException("You already have a pending claim on this item");
        }
        statusService.transition(item, ItemStatus.CLAIMED, actor);
        Claim saved = claimRepository.save(new Claim(item, actor, request.proofDetail().trim()));
        metrics.claimRecorded(ClaimStatus.PENDING.name());
        notificationService.notify(NotificationType.CLAIM_SUBMITTED, item.getOwner(),
                NotificationContext.of(item.getTitle()));
        log.info("Claim {} submitted on item {} by user {}", saved.getId(), item.getId(), actor.getId());
        return ClaimResponse.from(saved);
    }

    public void withdraw(Long claimId, User actor) {
        Claim claim = find(claimId);
        if (!claim.getClaimant().getId().equals(actor.getId())) {
            throw new ForbiddenException("Only the claimant can withdraw a claim");
        }
        requirePending(claim);
        claim.setStatus(ClaimStatus.WITHDRAWN);
        claimRepository.save(claim);
        releaseItem(claim.getItem(), actor);
        metrics.claimRecorded(ClaimStatus.WITHDRAWN.name());
    }

    public ClaimResponse approve(Long claimId, User reviewer) {
        Claim claim = find(claimId);
        requirePending(claim);
        statusService.transition(claim.getItem(), ItemStatus.VERIFIED, reviewer);
        markReviewed(claim, ClaimStatus.APPROVED, null, reviewer);
        notificationService.notify(NotificationType.CLAIM_APPROVED, claim.getClaimant(),
                NotificationContext.of(claim.getItem().getTitle()));
        return ClaimResponse.from(claim);
    }

    public ClaimResponse reject(Long claimId, String reviewNote, User reviewer) {
        Claim claim = find(claimId);
        requirePending(claim);
        releaseItem(claim.getItem(), reviewer);
        markReviewed(claim, ClaimStatus.REJECTED, reviewNote, reviewer);
        notificationService.notify(NotificationType.CLAIM_REJECTED, claim.getClaimant(),
                NotificationContext.of(claim.getItem().getTitle(), reviewNote));
        return ClaimResponse.from(claim);
    }

    public ClaimResponse markReturned(Long claimId, User reviewer) {
        Claim claim = find(claimId);
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new ConflictException("Only an approved claim can be marked as returned");
        }
        Item item = claim.getItem();
        statusService.transition(item, ItemStatus.RETURNED, reviewer);
        NotificationContext context = NotificationContext.of(item.getTitle());
        notificationService.notify(NotificationType.ITEM_RETURNED, claim.getClaimant(), context);
        notificationService.notify(NotificationType.ITEM_RETURNED, item.getOwner(), context);
        return ClaimResponse.from(claim);
    }

    @Transactional(readOnly = true)
    public List<ClaimResponse> listByStatus(ClaimStatus status) {
        return claimRepository.findByStatusOrderByCreatedAtAsc(status).stream().map(ClaimResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ClaimResponse> listOwn(User actor) {
        return claimRepository.findByClaimantIdOrderByCreatedAtDesc(actor.getId()).stream()
                .map(ClaimResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ClaimResponse get(Long claimId, User actor) {
        Claim claim = find(claimId);
        boolean allowed = claim.getClaimant().getId().equals(actor.getId())
                || actor.hasRole(RoleName.ROLE_SECURITY_STAFF) || actor.hasRole(RoleName.ROLE_ADMIN);
        if (!allowed) {
            throw new ForbiddenException("You cannot view this claim");
        }
        return ClaimResponse.from(claim);
    }

    private void releaseItem(Item item, User actor) {
        ItemStatus target = matchService.hasSuggestions(item) ? ItemStatus.MATCHED : ItemStatus.REPORTED;
        statusService.transition(item, target, actor);
    }

    private void markReviewed(Claim claim, ClaimStatus status, String note, User reviewer) {
        claim.setStatus(status);
        claim.setReviewNote(note);
        claim.setReviewedBy(reviewer);
        claim.setReviewedAt(Instant.now());
        claimRepository.save(claim);
        metrics.claimRecorded(status.name());
    }

    private void requirePending(Claim claim) {
        if (claim.getStatus() != ClaimStatus.PENDING) {
            throw new ConflictException("Claim is not pending (status " + claim.getStatus() + ")");
        }
    }

    private Claim find(Long id) {
        return claimRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + id));
    }
}
