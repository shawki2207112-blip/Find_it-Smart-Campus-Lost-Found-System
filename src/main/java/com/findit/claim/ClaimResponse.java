package com.findit.claim;

import com.findit.item.ItemStatus;
import java.time.Instant;

public record ClaimResponse(Long id, Long itemId, String itemTitle, ItemStatus itemStatus, Long claimantId,
                            String claimantName, String proofDetail, ClaimStatus status, String reviewNote,
                            Instant createdAt, Instant reviewedAt) {

    public static ClaimResponse from(Claim claim) {
        return new ClaimResponse(claim.getId(), claim.getItem().getId(), claim.getItem().getTitle(),
                claim.getItem().getStatus(), claim.getClaimant().getId(), claim.getClaimant().getFullName(),
                claim.getProofDetail(), claim.getStatus(), claim.getReviewNote(), claim.getCreatedAt(),
                claim.getReviewedAt());
    }
}
