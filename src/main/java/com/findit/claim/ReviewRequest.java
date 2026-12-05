package com.findit.claim;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of a claim rejection: the staff member must explain the decision. */
public record ReviewRequest(@NotBlank @Size(max = 1000) String reviewNote) {
}
