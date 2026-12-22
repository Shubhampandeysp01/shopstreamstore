package com.shopstream.store.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/assistant")
public class AssistantController {
    public record ChatRequest(@NotBlank @Size(max = 100) String sessionId,
                              @NotBlank @Size(max = 2000) String message,
                              @Size(max = 100) String confirmationToken,
                              @Pattern(regexp = "CONFIRM|CANCEL") String action) {}

    private final AssistantService service;

    public AssistantController(AssistantService service) { this.service = service; }

    @PostMapping("/chat")
    public AssistantService.Response chat(@Valid @RequestBody ChatRequest request) {
        return service.chat(request.sessionId(), request.message(), request.confirmationToken(), request.action());
    }
}
