package vn.edu.iuh.keymech.dto.product;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RecommendationResponse(List<ProductsResponse> products, List<Score> explanation) {
    public record Score(long productId, Double cosine, double layout, double switchType,
                        double sameCategory, double compatibility, double popularity,
                        double personalization, double coView, double coPurchase,
                        double stockPenalty, double total) {}
}
