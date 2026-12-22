package com.shopstream.store.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public interface ChatGateway {
    boolean configured();
    JsonNode complete(List<JsonNode> messages, JsonNode tools);
}
