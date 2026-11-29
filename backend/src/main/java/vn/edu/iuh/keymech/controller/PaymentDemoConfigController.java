package vn.edu.iuh.keymech.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.keymech.exception.BusinessException;

@RestController
public class PaymentDemoConfigController {

    private final boolean enabled;
    private final VietQrRecipient recipient;

    public PaymentDemoConfigController(@Value("${payment.demo.enabled:false}") boolean enabled,
                                       @Value("${payment.vietqr.bank-bin}") String bankBin,
                                       @Value("${payment.vietqr.account-number}") String accountNumber) {
        this.enabled = enabled;
        this.recipient = new VietQrRecipient(bankBin, accountNumber);
    }

    @GetMapping("/api/config/payment-demo")
    public Config config() {
        return new Config(enabled);
    }

    @GetMapping("/api/orders/payment-recipient")
    public VietQrRecipient recipient() {
        if (!recipient.bankBin().matches("[0-9]{6}") || !recipient.accountNumber().matches("[0-9]{1,32}")) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "VIETQR_RECIPIENT_UNAVAILABLE",
                "Thông tin tài khoản nhận VietQR chưa được cấu hình hợp lệ");
        }
        return recipient;
    }

    public record Config(boolean enabled) {}

    public record VietQrRecipient(String bankBin, String accountNumber) {}
}
