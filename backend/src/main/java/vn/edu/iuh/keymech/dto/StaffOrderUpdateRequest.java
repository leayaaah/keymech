package vn.edu.iuh.keymech.dto;

import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public final class StaffOrderUpdateRequest {

    private StaffOrderUpdateRequest() {}

    public record Status(JsonNode status, @Size(max = 100, message = "Mã vận đơn tối đa 100 ký tự") String trackingCode) {}

    public record Payment(JsonNode paymentStatus) {}
}
