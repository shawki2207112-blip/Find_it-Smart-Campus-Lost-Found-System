package com.findit.claim;

import com.findit.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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
@RequestMapping("/api/claims")
@Tag(name = "Claims")
public class ClaimController {

    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ClaimResponse> submit(@Valid @RequestBody ClaimRequest request,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        ClaimResponse created = claimService.submit(request, principal.getUser());
        return ResponseEntity.created(URI.create("/api/claims/" + created.id())).body(created);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ClaimResponse> myClaims(@AuthenticationPrincipal UserPrincipal principal) {
        return claimService.listOwn(principal.getUser());
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ClaimResponse get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return claimService.get(id, principal.getUser());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Void> withdraw(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        claimService.withdraw(id, principal.getUser());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/review")
    @PreAuthorize("hasRole('SECURITY_STAFF')")
    public List<ClaimResponse> listForReview(@RequestParam(defaultValue = "PENDING") ClaimStatus status) {
        return claimService.listByStatus(status);
    }

    @PutMapping("/review/{id}/approve")
    @PreAuthorize("hasRole('SECURITY_STAFF')")
    public ClaimResponse approve(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return claimService.approve(id, principal.getUser());
    }

    @PutMapping("/review/{id}/reject")
    @PreAuthorize("hasRole('SECURITY_STAFF')")
    public ClaimResponse reject(@PathVariable Long id, @Valid @RequestBody ReviewRequest request,
                                @AuthenticationPrincipal UserPrincipal principal) {
        return claimService.reject(id, request.reviewNote(), principal.getUser());
    }

    @PostMapping("/review/{id}/return")
    @PreAuthorize("hasRole('SECURITY_STAFF')")
    public ClaimResponse markReturned(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return claimService.markReturned(id, principal.getUser());
    }
}
