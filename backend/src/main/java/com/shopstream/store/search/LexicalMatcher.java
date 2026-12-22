package com.shopstream.store.search;

import com.shopstream.store.catalog.Product;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class LexicalMatcher {
    private static final Set<String> STOP_WORDS = Set.of("a", "an", "the", "for", "to", "of", "with", "in",
            "and", "my", "i", "me", "is", "it", "someone", "something", "who", "what", "on", "at", "but");

    private LexicalMatcher() {}

    public static Set<String> tokens(String text) {
        String cleaned = Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return Arrays.stream(cleaned.split("[^\\p{L}\\p{N}]+"))
                .filter(token -> !token.isBlank() && !STOP_WORDS.contains(token))
                .collect(Collectors.toSet());
    }

    public static double score(Set<String> query, Product product) {
        if (query.isEmpty()) return 0;
        Set<String> words = tokens(product.embeddingText());
        long matches = query.stream().filter(words::contains).count();
        return (double) matches / query.size();
    }
}
