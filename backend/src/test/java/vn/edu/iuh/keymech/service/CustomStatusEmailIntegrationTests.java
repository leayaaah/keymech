package vn.edu.iuh.keymech.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.iuh.keymech.dto.CustomRequestInput.Transition;
import vn.edu.iuh.keymech.model.CustomRequest;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.CustomStatus;
import vn.edu.iuh.keymech.model.enums.Role;

@SpringBootTest
class CustomStatusEmailIntegrationTests {
    @Autowired CustomRequestService customRequests;
    @Autowired TransactionTemplate transaction;
    @Autowired EntityManager entities;
    @MockitoBean JavaMailSender mail;

    @Test
    @DisplayName("A-07: email trạng thái Custom chỉ gửi sau commit")
    void sendsToOwnerOnlyWhenTransitionCommits() throws Exception {
        var fixture = transaction.execute(status -> {
            User owner = account(Role.CUSTOMER);
            User staff = account(Role.STAFF);
            var request = new CustomRequest();
            request.setRequestCode("CUS-" + UUID.randomUUID().toString().substring(0, 20));
            request.setUser(owner);
            request.setLayout("75%");
            request.setSwitchType("Linear");
            request.setQuotedPrice(BigDecimal.valueOf(1_200_000));
            entities.persist(request);
            return new Fixture(request.getId(), request.getRequestCode(), owner.getId(), owner.getEmail(), staff.getId());
        });
        when(mail.createMimeMessage()).thenAnswer(call -> new MimeMessage(Session.getInstance(new Properties())));
        try {
            var transition = new Transition(CustomStatus.QUOTED, "Đã gồm công lắp ráp.");
            transaction.executeWithoutResult(status -> {
                customRequests.changeStatus(fixture.requestId(), fixture.staffId(), transition);
                verifyNoInteractions(mail);
                status.setRollbackOnly();
            });
            transaction.executeWithoutResult(status -> {
                assertThat(entities.find(CustomRequest.class, fixture.requestId()).getStatus())
                    .isEqualTo(CustomStatus.PENDING);
                customRequests.changeStatus(fixture.requestId(), fixture.staffId(), transition);
                verifyNoInteractions(mail);
            });

            var message = ArgumentCaptor.forClass(MimeMessage.class);
            verify(mail, timeout(5000).times(1)).send(message.capture());
            assertThat(message.getValue().getAllRecipients()).singleElement()
                .satisfies(recipient -> assertThat(recipient.toString()).isEqualTo(fixture.ownerEmail()));
            assertThat(message.getValue().getSubject()).contains(fixture.requestCode());
        } finally {
            transaction.executeWithoutResult(status -> {
                entities.createQuery("delete from CustomRequestHistory h where h.customRequest.id = :id")
                    .setParameter("id", fixture.requestId()).executeUpdate();
                entities.remove(entities.find(CustomRequest.class, fixture.requestId()));
                entities.remove(entities.find(User.class, fixture.ownerId()));
                entities.remove(entities.find(User.class, fixture.staffId()));
            });
        }
    }

    private User account(Role role) {
        var account = new User();
        account.setEmail(UUID.randomUUID() + "@example.test");
        account.setFullName("Tài khoản kiểm thử");
        account.setPassword("test-only");
        account.setRole(role);
        entities.persist(account);
        return account;
    }

    private record Fixture(long requestId, String requestCode, long ownerId, String ownerEmail, long staffId) {}
}
