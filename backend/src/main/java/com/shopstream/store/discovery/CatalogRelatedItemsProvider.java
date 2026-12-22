package com.shopstream.store.discovery;

import com.shopstream.store.catalog.*;
import com.shopstream.store.search.ProductEmbeddingIndex;
import com.shopstream.store.search.Vectors;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class CatalogRelatedItemsProvider implements RelatedItemsProvider {
    private final CatalogService catalog;
    private final ProductEmbeddingIndex index;
    private record Rule(String id, String reason) {}

    private static final Map<String, List<Rule>> COMPLEMENTS = Map.ofEntries(
        Map.entry("PRD-001", List.of(rule("007", "Keeps your earbuds charged on longer journeys."), rule("010", "A durable charging cable for travel."), rule("011", "Protects your audio gear in your bag."))),
        Map.entry("PRD-002", List.of(rule("018", "Add a comfortable mouse to your workstation."), rule("019", "Organize cords connected to your hub."), rule("020", "Elevate your laptop for a better desk setup."))),
        Map.entry("PRD-004", List.of(rule("013", "Carry your essentials on a run."), rule("012", "Cushion your feet during training."), rule("014", "Stay hydrated on your workout."))),
        Map.entry("PRD-005", List.of(rule("015", "Filters for your pour-over brewer."), rule("016", "Grind fresh beans before brewing."), rule("017", "A cup for enjoying freshly brewed coffee."))),
        Map.entry("PRD-007", List.of(rule("001", "Wireless listening on the go."), rule("010", "Connect your devices to the power bank."), rule("011", "Carry your small travel accessories together."))),
        Map.entry("PRD-008", List.of(rule("004", "A matching layer for active days."), rule("012", "Comfortable training socks."), rule("013", "Keep your hands free while exercising."))),
        Map.entry("PRD-009", List.of(rule("018", "Pair with a portable mouse."), rule("010", "Keep your charging setup handy."), rule("007", "Power your devices away from an outlet."))),
        Map.entry("PRD-010", List.of(rule("007", "Power your devices from a portable battery."), rule("001", "Charge your wireless earbuds."), rule("009", "Complete your portable laptop setup."))),
        Map.entry("PRD-011", List.of(rule("001", "Keep your earbuds protected."), rule("010", "Carry your charging cable inside."), rule("007", "Keep your audio devices powered on longer trips."))),
        Map.entry("PRD-012", List.of(rule("004", "Lightweight shorts for training."), rule("013", "A belt for carrying your phone."), rule("014", "Hydration for your run."))),
        Map.entry("PRD-013", List.of(rule("004", "Complete your running outfit."), rule("012", "Extra comfort for long runs."), rule("014", "Stay hydrated during workouts."))),
        Map.entry("PRD-014", List.of(rule("004", "Breathable apparel for active days."), rule("013", "Carry small essentials on your walk."), rule("008", "A warm layer after exercise."))),
        Map.entry("PRD-015", List.of(rule("005", "Brew with a compatible ceramic dripper."), rule("016", "Prepare freshly ground coffee."), rule("017", "Serve your brewed coffee."))),
        Map.entry("PRD-016", List.of(rule("005", "Use freshly ground beans for pour-over."), rule("015", "Filter your freshly brewed coffee."), rule("017", "Serve your morning coffee."))),
        Map.entry("PRD-017", List.of(rule("005", "Brew coffee to fill your mug."), rule("016", "Fresh grounds for your morning cup."), rule("015", "Keep your pour-over supplies stocked."))),
        Map.entry("PRD-018", List.of(rule("002", "Connect your laptop's desk peripherals."), rule("019", "Keep workspace cables tidy."), rule("020", "Lift your laptop for a comfortable setup."))),
        Map.entry("PRD-019", List.of(rule("002", "Keep hub connections organized."), rule("018", "Complete your desk setup."), rule("010", "Organize your charging lead."))),
        Map.entry("PRD-020", List.of(rule("002", "Expand your laptop connectivity."), rule("018", "Use an external mouse at your desk."), rule("019", "Keep cables organized under your stand.")))
    );

    public CatalogRelatedItemsProvider(CatalogService catalog, ProductEmbeddingIndex index) {
        this.catalog = catalog;
        this.index = index;
    }

    @Override
    public List<Item> related(String productId, RelationType type) {
        Product source = catalog.get(productId);
        if (type == RelationType.COMPLEMENT) {
            Map<String, Product> products = new HashMap<>();
            catalog.products(null).forEach(product -> products.put(product.getId(), product));
            return COMPLEMENTS.getOrDefault(productId, List.of()).stream()
                    .filter(rule -> !productId.equals(rule.id()) && products.containsKey(rule.id()))
                    .sorted(Comparator.comparing(rule -> products.get(rule.id()).getStatus() != ProductStatus.ACTIVE))
                    .limit(6).map(rule -> item(products.get(rule.id()), rule.reason())).toList();
        }
        ProductEmbeddingIndex.Snapshot snapshot = index.snapshot();
        return catalog.products(source.getCategory()).stream()
                .filter(product -> !product.getId().equals(productId))
                .sorted(Comparator.comparing((Product product) -> product.getStatus() != ProductStatus.ACTIVE)
                        .thenComparing(Comparator.comparingDouble((Product product) -> similarity(source, product, snapshot)).reversed())
                        .thenComparing(Product::getId))
                .limit(6).map(candidate -> item(candidate, reason(source, candidate))).toList();
    }

    private double similarity(Product source, Product target, ProductEmbeddingIndex.Snapshot snapshot) {
        float[] a = snapshot.vectors().get(source.getId());
        float[] b = snapshot.vectors().get(target.getId());
        if (a != null && b != null && a.length == b.length) return Vectors.cosine(a, b);
        return source.tagList().stream().filter(target.tagList()::contains).count();
    }

    private String reason(Product source, Product target) {
        return source.tagList().stream().filter(target.tagList()::contains).findFirst()
                .map(tag -> "Shares your interest in " + tag + ".").orElse("Another option in the same category.");
    }

    private static Rule rule(String id, String reason) { return new Rule("PRD-" + id, reason); }

    private Item item(Product product, String reason) {
        return new Item(product.getId(), product.getName(), product.getPrice(), reason, ProductDto.from(product));
    }
}
