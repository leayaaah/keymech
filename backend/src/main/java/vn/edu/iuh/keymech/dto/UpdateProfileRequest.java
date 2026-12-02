package vn.edu.iuh.keymech.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự") String fullName,
    @Email @Size(max = 150, message = "Email tối đa 150 ký tự") String email,
    @Size(max = 15, message = "Số điện thoại tối đa 15 ký tự") String phone,
    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự") String address
) {}
