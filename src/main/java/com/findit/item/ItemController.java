package com.findit.item;

import com.findit.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/items")
@Tag(name = "Items")
public class ItemController {

    private final ItemService itemService;

    public ItemController(ItemService itemService) {
        this.itemService = itemService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ItemResponse> create(@Valid @RequestBody ItemRequest request,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        ItemResponse created = itemService.create(request, principal.getUser());
        return ResponseEntity.created(URI.create("/api/items/" + created.id())).body(created);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public Page<ItemResponse> search(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) ItemType type,
            @RequestParam(required = false) ItemStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal) {
        ItemSearchCriteria criteria = new ItemSearchCriteria(category, location, type, status, fromDate, toDate);
        return itemService.search(criteria, pageable, principal.getUser());
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ItemResponse> myItems(@AuthenticationPrincipal UserPrincipal principal) {
        return itemService.listOwn(principal.getUser());
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ItemResponse get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return itemService.get(id, principal.getUser());
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("isAuthenticated()")
    public List<ItemStatusHistoryResponse> history(@PathVariable Long id) {
        return itemService.history(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STUDENT')")
    public ItemResponse update(@PathVariable Long id, @Valid @RequestBody ItemRequest request,
                               @AuthenticationPrincipal UserPrincipal principal) {
        return itemService.update(id, request, principal.getUser());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('STUDENT','ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        itemService.delete(id, principal.getUser());
        return ResponseEntity.noContent().build();
    }
}
