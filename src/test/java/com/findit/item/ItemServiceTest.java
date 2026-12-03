package com.findit.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.findit.TestData;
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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

    @Mock
    private ItemRepository itemRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ItemStatusService statusService;
    @Mock
    private ItemStatusHistoryRepository historyRepository;
    @Mock
    private MatchService matchService;
    @Mock
    private MatchSuggestionRepository matchRepository;
    @Mock
    private ClaimRepository claimRepository;

    private ItemService itemService;
    private final User owner = TestData.user(1L, "Owner", RoleName.ROLE_STUDENT);
    private final User other = TestData.user(2L, "Other", RoleName.ROLE_STUDENT);
    private final User admin = TestData.user(3L, "Admin", RoleName.ROLE_ADMIN);
    private final Category category = TestData.category(7L, "Electronics");

    @BeforeEach
    void setUp() {
        itemService = new ItemService(itemRepository, categoryRepository, statusService, historyRepository,
                matchService, matchRepository, claimRepository, new FindItMetrics(new SimpleMeterRegistry()));
    }

    private ItemRequest request(String title) {
        return new ItemRequest(ItemType.LOST, title, "Black phone with a crack", 7L, "Library",
                LocalDate.now(), null);
    }

    private Item storedItem(ItemStatus status) {
        return TestData.item(100L, ItemType.LOST, "Phone", "Black phone", category, "Library", LocalDate.now(),
                owner, status);
    }

    @Test
    void create_setsOwnerAndReportedStatus_andTriggersMatching() {
        when(categoryRepository.findById(7L)).thenReturn(Optional.of(category));
        when(itemRepository.save(any(Item.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ItemResponse response = itemService.create(request("  Phone  "), owner);

        assertEquals(ItemStatus.REPORTED, response.status());
        assertEquals(owner.getId(), response.ownerId());
        assertEquals("Phone", response.title());
        verify(statusService).recordInitial(any(Item.class), org.mockito.ArgumentMatchers.eq(owner));
        verify(matchService).findMatches(any(Item.class), org.mockito.ArgumentMatchers.eq(owner));
    }

    @Test
    void create_unknownCategory_throwsNotFound() {
        when(categoryRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> itemService.create(request("Phone"), owner));

        verify(matchService, never()).findMatches(any(Item.class), any(User.class));
    }

    @Test
    void update_byNonOwner_throwsForbidden() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(storedItem(ItemStatus.REPORTED)));

        assertThrows(ForbiddenException.class, () -> itemService.update(100L, request("Hacked"), other));

        verify(itemRepository, never()).save(any(Item.class));
    }

    @Test
    void update_byOwner_changesFields() {
        Item item = storedItem(ItemStatus.REPORTED);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(categoryRepository.findById(7L)).thenReturn(Optional.of(category));
        when(itemRepository.save(item)).thenReturn(item);

        ItemResponse response = itemService.update(100L, request("New title"), owner);

        assertEquals("New title", response.title());
    }

    @Test
    void update_whenAlreadyClaimed_throwsConflict() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(storedItem(ItemStatus.CLAIMED)));

        assertThrows(ConflictException.class, () -> itemService.update(100L, request("Late edit"), owner));
    }

    @Test
    void delete_byAdmin_removesItemAndDependentRows() {
        Item item = storedItem(ItemStatus.REPORTED);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));

        itemService.delete(100L, admin);

        verify(matchRepository).deleteByItemId(100L);
        verify(claimRepository).deleteByItemId(100L);
        verify(historyRepository).deleteByItemId(100L);
        verify(itemRepository).delete(item);
    }

    @Test
    void delete_byOtherStudent_throwsForbidden() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(storedItem(ItemStatus.REPORTED)));

        assertThrows(ForbiddenException.class, () -> itemService.delete(100L, other));

        verify(itemRepository, never()).delete(any(Item.class));
    }

    @Test
    void get_byOtherStudent_hidesDescriptionAndOwner() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(storedItem(ItemStatus.REPORTED)));

        ItemResponse response = itemService.get(100L, other);

        assertNull(response.description());
        assertNull(response.ownerId());
        assertEquals("Phone", response.title());
    }

    @Test
    void get_byOwner_showsFullDetails() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(storedItem(ItemStatus.REPORTED)));

        ItemResponse response = itemService.get(100L, owner);

        assertNotNull(response.description());
        assertEquals(owner.getId(), response.ownerId());
    }
}
