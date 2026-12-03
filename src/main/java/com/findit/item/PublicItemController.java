package com.findit.item;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Unauthenticated endpoint for the landing page: recent open items without sensitive fields. */
@RestController
@RequestMapping("/api/public")
@Tag(name = "Public")
public class PublicItemController {

    private final ItemService itemService;

    public PublicItemController(ItemService itemService) {
        this.itemService = itemService;
    }

    @GetMapping("/items/recent")
    public List<ItemResponse> recentItems() {
        return itemService.recentPublic();
    }
}
