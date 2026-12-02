package com.findit.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.findit.TestData;
import com.findit.category.Category;
import com.findit.common.BadRequestException;
import com.findit.common.ConflictException;
import com.findit.common.FindItMetrics;
import com.findit.common.ForbiddenException;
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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private ItemStatusService statusService;
    @Mock
    private MatchService matchService;
    @Mock
    private NotificationService notificationService;

    private ClaimService claimService;

    private final User finder = TestData.user(1L, "Finder", RoleName.ROLE_STUDENT);
    private final User claimant = TestData.user(2L, "Claimant", RoleName.ROLE_STUDENT);
    private final User staff = TestData.user(3L, "Staff", RoleName.ROLE_SECURITY_STAFF);
    private final Category category = TestData.category(1L, "Keys");
    private Item foundItem;

    @BeforeEach
    void setUp() {
        claimService = new ClaimService(claimRepository, itemRepository, statusService, matchService,
                notificationService, new FindItMetrics(new SimpleMeterRegistry()));
        foundItem = TestData.item(50L, ItemType.FOUND, "Keys", "Silver keys with red tag", category, "Gym",
                LocalDate.now(), finder, ItemStatus.REPORTED);
    }

    private Claim pendingClaim() {
        Claim claim = new Claim(foundItem, claimant, "Red tag says Bob");
        claim.setId(9L);
        return claim;
    }

    @Test
    void submit_ownItem_throwsForbidden() {
        when(itemRepository.findById(50L)).thenReturn(Optional.of(foundItem));

        assertThrows(ForbiddenException.class,
                () -> claimService.submit(new ClaimRequest(50L, "my own keys"), finder));

        verify(claimRepository, never()).save(any(Claim.class));
    }

    @Test
    void submit_lostItem_throwsBadRequest() {
        foundItem.setType(ItemType.LOST);
        when(itemRepository.findById(50L)).thenReturn(Optional.of(foundItem));

        assertThrows(BadRequestException.class,
                () -> claimService.submit(new ClaimRequest(50L, "proof"), claimant));
    }

    @Test
    void submit_duplicatePendingClaim_throwsConflict() {
        when(itemRepository.findById(50L)).thenReturn(Optional.of(foundItem));
        when(claimRepository.existsByItemAndClaimantAndStatus(foundItem, claimant, ClaimStatus.PENDING))
                .thenReturn(true);

        assertThrows(ConflictException.class,
                () -> claimService.submit(new ClaimRequest(50L, "proof"), claimant));

        verify(statusService, never()).transition(any(Item.class), any(ItemStatus.class), any(User.class));
    }

    @Test
    void submit_valid_movesItemToClaimedAndNotifiesPoster() {
        when(itemRepository.findById(50L)).thenReturn(Optional.of(foundItem));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse response = claimService.submit(new ClaimRequest(50L, "  Red tag says Bob "), claimant);

        assertEquals(ClaimStatus.PENDING, response.status());
        assertEquals("Red tag says Bob", response.proofDetail());
        verify(statusService).transition(foundItem, ItemStatus.CLAIMED, claimant);
        verify(notificationService).notify(eq(NotificationType.CLAIM_SUBMITTED), eq(finder),
                any(NotificationContext.class));
    }

    @Test
    void submit_itemAlreadyClaimed_propagatesConflictAndSavesNoClaim() {
        when(itemRepository.findById(50L)).thenReturn(Optional.of(foundItem));
        doThrow(new ConflictException("Invalid status transition: CLAIMED -> CLAIMED"))
                .when(statusService).transition(foundItem, ItemStatus.CLAIMED, claimant);

        assertThrows(ConflictException.class,
                () -> claimService.submit(new ClaimRequest(50L, "proof"), claimant));

        verify(claimRepository, never()).save(any(Claim.class));
    }

    @Test
    void approve_movesItemToVerifiedAndNotifiesClaimant() {
        Claim claim = pendingClaim();
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));

        ClaimResponse response = claimService.approve(9L, staff);

        assertEquals(ClaimStatus.APPROVED, response.status());
        assertEquals(staff, claim.getReviewedBy());
        verify(statusService).transition(foundItem, ItemStatus.VERIFIED, staff);
        verify(notificationService).notify(eq(NotificationType.CLAIM_APPROVED), eq(claimant),
                any(NotificationContext.class));
    }

    @Test
    void approve_claimNotPending_throwsConflict() {
        Claim claim = pendingClaim();
        claim.setStatus(ClaimStatus.REJECTED);
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));

        assertThrows(ConflictException.class, () -> claimService.approve(9L, staff));

        verify(statusService, never()).transition(any(Item.class), any(ItemStatus.class), any(User.class));
    }

    @Test
    void reject_withoutSuggestions_returnsItemToReported() {
        Claim claim = pendingClaim();
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));
        when(matchService.hasSuggestions(foundItem)).thenReturn(false);

        ClaimResponse response = claimService.reject(9L, "Proof does not match", staff);

        assertEquals(ClaimStatus.REJECTED, response.status());
        assertEquals("Proof does not match", response.reviewNote());
        verify(statusService).transition(foundItem, ItemStatus.REPORTED, staff);
        verify(notificationService).notify(eq(NotificationType.CLAIM_REJECTED), eq(claimant),
                any(NotificationContext.class));
    }

    @Test
    void reject_withSuggestions_returnsItemToMatched() {
        Claim claim = pendingClaim();
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));
        when(matchService.hasSuggestions(foundItem)).thenReturn(true);

        claimService.reject(9L, "Wrong colour", staff);

        verify(statusService).transition(foundItem, ItemStatus.MATCHED, staff);
    }

    @Test
    void markReturned_approvedClaim_returnsItemAndNotifiesBothParties() {
        Claim claim = pendingClaim();
        claim.setStatus(ClaimStatus.APPROVED);
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));

        claimService.markReturned(9L, staff);

        verify(statusService).transition(foundItem, ItemStatus.RETURNED, staff);
        verify(notificationService).notify(eq(NotificationType.ITEM_RETURNED), eq(claimant),
                any(NotificationContext.class));
        verify(notificationService).notify(eq(NotificationType.ITEM_RETURNED), eq(finder),
                any(NotificationContext.class));
    }

    @Test
    void markReturned_pendingClaim_throwsConflict() {
        when(claimRepository.findById(9L)).thenReturn(Optional.of(pendingClaim()));

        assertThrows(ConflictException.class, () -> claimService.markReturned(9L, staff));

        verify(statusService, never()).transition(any(Item.class), any(ItemStatus.class), any(User.class));
    }

    @Test
    void withdraw_byAnotherUser_throwsForbidden() {
        when(claimRepository.findById(9L)).thenReturn(Optional.of(pendingClaim()));

        assertThrows(ForbiddenException.class, () -> claimService.withdraw(9L, finder));
    }

    @Test
    void withdraw_byClaimant_releasesItem() {
        Claim claim = pendingClaim();
        when(claimRepository.findById(9L)).thenReturn(Optional.of(claim));
        when(matchService.hasSuggestions(foundItem)).thenReturn(false);

        claimService.withdraw(9L, claimant);

        assertEquals(ClaimStatus.WITHDRAWN, claim.getStatus());
        verify(statusService).transition(foundItem, ItemStatus.REPORTED, claimant);
    }
}
