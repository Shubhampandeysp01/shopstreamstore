package com.shopstream.store.search;

import java.util.List;

public interface EmbeddingGateway {
    boolean configured();
    String model();
    List<float[]> embed(List<String> texts);

    default List<float[]> embedDocuments(List<String> documents) {
        return embed(documents);
    }

    default float[] embedQuery(String query) {
        return embed(List.of(query)).get(0);
    }
}
