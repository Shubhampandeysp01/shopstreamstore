package com.shopstream.store.search;

import com.shopstream.store.catalog.Category;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/search")
public class SearchController {
    public record SearchRequest(@NotBlank @Size(max = 500) String query, @Min(1) @Max(50) Integer limit, Category category) {}
    private final SearchService service;

    public SearchController(SearchService service) { this.service = service; }

    @PostMapping("/semantic")
    public SearchService.Response search(@Valid @RequestBody SearchRequest request) {
        return service.search(request.query(), request.limit() == null ? 10 : request.limit(), request.category());
    }
}
