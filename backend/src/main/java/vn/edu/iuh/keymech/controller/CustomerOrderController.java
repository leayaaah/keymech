package vn.edu.iuh.keymech.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;
import vn.edu.iuh.keymech.dto.CustomerOrderResponse;
import vn.edu.iuh.keymech.dto.PageResponse;
import vn.edu.iuh.keymech.security.AppUserDetails;
import vn.edu.iuh.keymech.service.CustomerOrderService;

@RestController
@RequestMapping("/api/orders/my")
public class CustomerOrderController {

    private final CustomerOrderService orders;

    public CustomerOrderController(CustomerOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public PageResponse<CustomerOrderResponse.Summary> list(@AuthenticationPrincipal AppUserDetails customer,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return orders.list(customer.getId(), page, size);
    }

    @GetMapping("/{id}")
    public CustomerOrderResponse detail(@AuthenticationPrincipal AppUserDetails customer, @PathVariable long id) {
        return orders.detail(customer.getId(), id);
    }

    @PutMapping("/{id}/cancel")
    public CustomerOrderResponse cancel(@AuthenticationPrincipal AppUserDetails customer, @PathVariable long id) {
        return orders.cancel(customer.getId(), id);
    }

    @PostMapping("/{id}/reorder")
    public CustomerOrderResponse.Reorder reorder(@AuthenticationPrincipal AppUserDetails customer,
                                                   @PathVariable long id, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            return orders.reorder(customer.getId(), id, session);
        }
    }
}
