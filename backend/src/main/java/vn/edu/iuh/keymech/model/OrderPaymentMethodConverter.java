package vn.edu.iuh.keymech.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;

@Converter
public class OrderPaymentMethodConverter implements AttributeConverter<PaymentMethod, String> {

    @Override
    public String convertToDatabaseColumn(PaymentMethod method) {
        return method == null ? null : method.name();
    }

    @Override
    public PaymentMethod convertToEntityAttribute(String value) {
        if (value == null) {
            return null;
        }
        // Hai giá trị do các bản VietQR trước đây ghi vào orders.
        return switch (value) {
            case "VIETQR", "VIETQR_DEMO" -> PaymentMethod.BANK_TRANSFER;
            default -> PaymentMethod.valueOf(value);
        };
    }
}
