package vn.edu.iuh.keymech.dto;

import java.util.List;
import java.util.UUID;

public record ChatResponse(String answer, List<ChatProductResponse> products,
                           List<String> suggestions, String mode, ChatContext context, String intent, UUID answerId) {
    public ChatResponse(String answer, List<ChatProductResponse> products, List<String> suggestions, String mode,
                        ChatContext context, String intent) {
        this(answer, products, suggestions, mode, context, intent, null);
    }

    public ChatResponse(String answer, List<ChatProductResponse> products, List<String> suggestions, String mode) {
        this(answer, products, suggestions, mode, null, null);
    }

    public ChatResponse withAnswerId(UUID id) {
        return new ChatResponse(answer, products, suggestions, mode, context, intent, id);
    }
}
