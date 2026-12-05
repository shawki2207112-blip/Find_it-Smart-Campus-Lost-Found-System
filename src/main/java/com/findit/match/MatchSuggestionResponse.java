package com.findit.match;

import com.findit.item.ItemResponse;
import java.time.Instant;

/** A suggested pair. Items owned by the viewer are shown in full, the counterpart only with non-sensitive fields. */
public record MatchSuggestionResponse(Long id, int score, ItemResponse lostItem, ItemResponse foundItem,
                                      Instant createdAt) {
}
