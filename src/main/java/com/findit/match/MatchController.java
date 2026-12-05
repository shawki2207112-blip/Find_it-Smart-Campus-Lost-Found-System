package com.findit.match;

import com.findit.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches")
@Tag(name = "Matches")
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<MatchSuggestionResponse> mySuggestions(@AuthenticationPrincipal UserPrincipal principal) {
        return matchService.listForUser(principal.getUser());
    }

    @GetMapping("/item/{itemId}")
    @PreAuthorize("hasRole('STUDENT')")
    public List<MatchSuggestionResponse> forItem(@PathVariable Long itemId,
                                                 @AuthenticationPrincipal UserPrincipal principal) {
        return matchService.listForItem(itemId, principal.getUser());
    }
}
