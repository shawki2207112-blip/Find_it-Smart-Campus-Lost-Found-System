package com.findit.claim;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClaimRequest(@NotNull Long itemId, @NotBlank @Size(max = 2000) String proofDetail) {
}
