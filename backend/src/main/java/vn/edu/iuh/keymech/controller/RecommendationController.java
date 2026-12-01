package vn.edu.iuh.keymech.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.keymech.dto.product.RecommendationResponse;
import vn.edu.iuh.keymech.security.AppUserDetails;
import vn.edu.iuh.keymech.service.RecommendationService;

@RestController
@RequestMapping("/api/products")
public class RecommendationController {
    private final RecommendationService recommendations;

    public RecommendationController(RecommendationService recommendations) {
        this.recommendations = recommendations;
    }

    @GetMapping("/featured")
    public ResponseEntity<RecommendationResponse> featured(@RequestParam(defaultValue = "4") int limit,
            @RequestParam(defaultValue = "false") boolean explain, @AuthenticationPrincipal AppUserDetails principal) {
        Long customerId = principal != null && "CUSTOMER".equals(principal.getRole()) ? principal.getId() : null;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
            .body(recommendations.featured(limit, explain, customerId));
    }

    @GetMapping("/{id}/related")
    public RecommendationResponse related(@PathVariable long id, @RequestParam(defaultValue = "4") int limit,
                                          @RequestParam(defaultValue = "false") boolean explain) {
        return recommendations.related(id, limit, explain);
    }
}
