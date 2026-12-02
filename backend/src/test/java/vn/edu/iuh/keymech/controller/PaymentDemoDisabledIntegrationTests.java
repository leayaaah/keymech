package vn.edu.iuh.keymech.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
    "payment.demo.enabled=false",
    "payment.vietqr.bank-bin=",
    "payment.vietqr.account-number="
})
class PaymentDemoDisabledIntegrationTests {

    @Autowired WebApplicationContext context;

    @Test
    void tcVietQr07_demoPostIsNotRegisteredWhenDisabled() throws Exception {
        assertThat(context.getBeansOfType(DemoBankTransferController.class)).isEmpty();
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
            .defaultRequest(get("/").with(csrf()))
            .build();
        mvc.perform(get("/api/config/payment-demo"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post("/api/orders/my/1/simulate-bank-transfer").with(user("customer").roles("CUSTOMER")))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/payment-recipient").with(user("customer").roles("CUSTOMER")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.error").value("VIETQR_RECIPIENT_UNAVAILABLE"));
    }
}
