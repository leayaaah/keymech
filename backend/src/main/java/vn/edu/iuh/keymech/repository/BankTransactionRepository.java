package vn.edu.iuh.keymech.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.edu.iuh.keymech.model.BankTransaction;

@Repository
public class BankTransactionRepository {

    private final JdbcTemplate jdbc;

    public BankTransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<BankTransaction> findByReference(String reference) {
        return jdbc.query("""
            SELECT id, reference, source, received_order_code, amount, order_id, result
            FROM bank_transaction WHERE reference = ?
            """, (row, index) -> new BankTransaction(row.getString("id"), row.getString("reference"),
                BankTransaction.Source.valueOf(row.getString("source")), row.getString("received_order_code"),
                row.getBigDecimal("amount"), row.getObject("order_id", Long.class),
                BankTransaction.Result.valueOf(row.getString("result"))), reference).stream().findFirst();
    }

    public BankTransaction saveOnce(BankTransaction transaction) {
        // MariaDB tuần tự hóa các giao dịch tranh cùng mã. So sánh ID thay vì số dòng bị ảnh hưởng.
        jdbc.update("""
            INSERT INTO bank_transaction (id, reference, source, received_order_code, amount, order_id, result, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE id = id
            """, transaction.id(), transaction.reference(), transaction.source().name(), transaction.orderCode(),
            transaction.amount(), transaction.orderId(), transaction.result().name(), LocalDateTime.now());
        return findByReference(transaction.reference()).orElseThrow();
    }
}
