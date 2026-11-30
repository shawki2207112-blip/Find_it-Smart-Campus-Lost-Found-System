package com.findit.match;

import com.findit.item.Item;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchSuggestionRepository extends JpaRepository<MatchSuggestion, Long> {

    boolean existsByLostItemAndFoundItem(Item lostItem, Item foundItem);

    boolean existsByLostItemIdOrFoundItemId(Long lostItemId, Long foundItemId);

    List<MatchSuggestion> findByLostItemOwnerIdOrFoundItemOwnerIdOrderByScoreDesc(Long lostOwnerId, Long foundOwnerId);

    List<MatchSuggestion> findByLostItemIdOrFoundItemIdOrderByScoreDesc(Long lostItemId, Long foundItemId);

    @Modifying
    @Query("delete from MatchSuggestion m where m.lostItem.id = :itemId or m.foundItem.id = :itemId")
    void deleteByItemId(@Param("itemId") Long itemId);
}
