package vn.edu.iuh.keymech.controller;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.model.BankTransaction.Result;
import vn.edu.iuh.keymech.security.AppUserDetails;
import vn.edu.iuh.keymech.service.BankPaymentService;

@RestController
@ConditionalOnProperty(name = "payment.demo.enabled", havingValue = "true")
public class DemoBankTransferController {

    private final BankPaymentService payments;

    public DemoBankTransferController(BankPaymentService payments) {
        this.payments = payments;
        LoggerFactory.getLogger(DemoBankTransferController.class)
            .warn("Đã bật mô phỏng chuyển khoản VietQR. Chỉ sử dụng với CSDL demo riêng.");
    }

    @PostMapping("/api/orders/my/{id}/simulate-bank-transfer")
    public Confirmation simulate(@AuthenticationPrincipal AppUserDetails customer, @PathVariable long id) {
        var receipt = payments.simulateTransfer(customer.getId(), id);
        if (receipt.result() == Result.PAYMENT_EXPIRED) {
            throw new BusinessException("PAYMENT_EXPIRED", "Đơn hàng đã hết thời hạn thanh toán");
        }
        if (receipt.result() != Result.APPLIED) {
            throw new BusinessException("PAYMENT_NOT_EDITABLE", "Không thể mô phỏng chuyển khoản cho đơn hàng này");
        }
        return new Confirmation(receipt.reference(), receipt.result());
    }

    public record Confirmation(String reference, Result result) {}
}
