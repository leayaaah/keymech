package vn.edu.iuh.keymech.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ChatFeedbackRequest(@NotNull UUID answerId, @NotNull Boolean correct) {}
