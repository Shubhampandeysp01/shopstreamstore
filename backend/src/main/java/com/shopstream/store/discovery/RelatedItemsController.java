package com.shopstream.store.discovery;

import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/products")
public class RelatedItemsController {
    private final RelatedItemsProvider provider;
    public RelatedItemsController(RelatedItemsProvider provider) { this.provider = provider; }

    @GetMapping("/{id}/related")
    public List<RelatedItemsProvider.Item> related(@PathVariable String id,
            @RequestParam(defaultValue = "SIMILAR") RelationType type) {
        return provider.related(id, type);
    }
}
