package vn.edu.iuh.keymech.dto;

import java.util.UUID;

public record ChatMessageResponse(String role, String content, UUID answerId, Boolean correct) {
    public ChatMessageResponse(String role, String content) {
        this(role, content, null, null);
    }
}
