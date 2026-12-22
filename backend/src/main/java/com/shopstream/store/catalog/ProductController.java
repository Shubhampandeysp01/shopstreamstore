package com.shopstream.store.catalog;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/products")
public class ProductController {
    private final CatalogService catalog;
    public ProductController(CatalogService catalog) { this.catalog = catalog; }

    @GetMapping
    public CatalogService.ProductPage products(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size, @RequestParam(required = false) Category category,
            @RequestParam(required = false) String q) {
        return catalog.list(page, size, category, q);
    }

    @GetMapping("/{id}")
    public ProductDto product(@PathVariable String id) {
        return ProductDto.from(catalog.get(id));
    }
}
