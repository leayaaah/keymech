package vn.edu.iuh.keymech.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.dto.product.RecommendationResponse;
import vn.edu.iuh.keymech.dto.product.RecommendationResponse.Score;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ProductRepository;
import vn.edu.iuh.keymech.repository.RecommendationRepository;

import static vn.edu.iuh.keymech.model.enums.VisibilityStatus.ACTIVE;

@Service
@Transactional(readOnly = true)
public class RecommendationService {
    private static final long RELATED_TTL = Duration.ofMinutes(5).toNanos();
    private static final int RELATED_CACHE_SIZE = 256;
    private static final Comparator<Ranked> BY_SCORE = Comparator
        .comparingDouble((Ranked item) -> item.score().total()).reversed()
        .thenComparing(item -> item.product().getId());

    private final ProductRepository products;
    private final RecommendationRepository signals;
    private final CustomCatalogService customCatalog;
    private final Environment environment;
    private final LinkedHashMap<Long, CachedNeighbors> neighborCache = new LinkedHashMap<>(16, 0.75f, true);

    public RecommendationService(ProductRepository products, RecommendationRepository signals,
                                 CustomCatalogService customCatalog, Environment environment) {
        this.products = products;
        this.signals = signals;
        this.customCatalog = customCatalog;
        this.environment = environment;
    }

    public RecommendationResponse featured(int limit, boolean explain) {
        validateLimit(limit);
        var catalog = products.findVisibleForRecommendations(ACTIVE);
        Map<Long, Double> popularity = signals.popularity();
        double max = catalog.stream().mapToDouble(p -> popularity.getOrDefault(p.getId(), 0.0)).max().orElse(0.0);
        var ranked = catalog.stream().map(product -> {
            double normalized = max == 0 ? 0 : popularity.getOrDefault(product.getId(), 0.0) / max;
            return rank(product, null, 0, 0, 0, 0, normalized);
        }).sorted(BY_SCORE).toList();
        if (max == 0) return response(ranked.stream().limit(limit).toList(), explain);

        Map<Long, Integer> perCategory = new HashMap<>();
        var selected = new ArrayList<Ranked>();
        for (Ranked item : ranked) {
            long categoryId = item.product().getCategory().getId();
            if (perCategory.getOrDefault(categoryId, 0) >= 2) continue;
            selected.add(item);
            perCategory.merge(categoryId, 1, Integer::sum);
            if (selected.size() == limit) break;
        }
        return response(selected, explain);
    }

    public RecommendationResponse related(long productId, int limit, boolean explain) {
        validateLimit(limit);
        var catalog = products.findVisibleForRecommendations(ACTIVE);
        Product source = catalog.stream().filter(p -> p.getId().equals(productId)).findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm công khai"));
        var candidates = catalog.stream().filter(p -> !p.getId().equals(productId)).toList();
        Map<Long, Double> neighbors = neighbors(productId);
        Set<Long> compatible = customCatalog.compatibleParts(source, candidates);
        boolean kit = "kit-ban-phim".equals(source.getCategory().getSlug());
        var ranked = new ArrayList<Ranked>();
        for (Product p : candidates) {
            boolean matchesKit = compatible.contains(p.getId());
            boolean sameCategory = source.getCategory().getId().equals(p.getCategory().getId());
            if (kit && !matchesKit && !sameCategory) continue;
            Double cosine = neighbors.get(p.getId());
            if (cosine == null && !matchesKit) continue;
            ranked.add(relatedRank(source, p, cosine, matchesKit));
        }
        ranked.sort(BY_SCORE);

        Set<Long> seen = new HashSet<>();
        ranked.forEach(item -> seen.add(item.product().getId()));
        if (ranked.size() < limit) {
            fallback(source, catalog).stream()
                .filter(p -> !kit || p.getCategory().getId().equals(source.getCategory().getId()))
                .filter(p -> !seen.contains(p.getId()))
                .map(p -> relatedRank(source, p, null, false))
                .sorted(Comparator.comparingDouble((Ranked item) -> item.score().switchType()).reversed()
                    .thenComparing(item -> item.product().getId()))
                .forEach(ranked::add);
        }
        return response(ranked.stream()
            .sorted(Comparator.comparing(item -> item.product().getStockQuantity() <= 0))
            .limit(limit).toList(), explain);
    }

    private List<Product> fallback(Product source, List<Product> catalog) {
        if (source.getLayout() != null && !source.getLayout().isBlank()) {
            return catalog.stream().filter(p -> source.getLayout().equals(p.getLayout())).limit(12)
                .filter(p -> !p.getId().equals(source.getId())).toList();
        }
        if (source.getSwitchType() == null || source.getSwitchType().isBlank()) return List.of();
        return catalog.stream().limit(24)
            .filter(p -> !p.getId().equals(source.getId()) && source.getSwitchType().equals(p.getSwitchType()))
            .toList();
    }

    private Ranked relatedRank(Product source, Product product, Double cosine, boolean compatible) {
        double layout = matches(source.getLayout(), product.getLayout()) ? 0.15 : 0;
        double switchType = matches(source.getSwitchType(), product.getSwitchType()) ? 0.10 : 0;
        double sameCategory = source.getCategory().getId().equals(product.getCategory().getId()) ? 0.20 : 0;
        return rank(product, cosine, layout, switchType, sameCategory, compatible ? 1.5 : 0, 0);
    }

    private Ranked rank(Product product, Double cosine, double layout, double switchType,
                        double category, double compatibility, double popularity) {
        double stockPenalty = product.getStockQuantity() <= 0 ? 4 : 0;
        double total = (cosine == null ? 0 : cosine) + layout + switchType + category
            + compatibility + popularity - stockPenalty;
        return new Ranked(product, new Score(product.getId(), cosine, layout, switchType, category,
            compatibility, popularity, stockPenalty, total));
    }

    private Map<Long, Double> neighbors(long productId) {
        synchronized (neighborCache) {
            var cached = neighborCache.get(productId);
            if (cached != null && System.nanoTime() - cached.cachedAt() < RELATED_TTL) return cached.scores();
        }
        var loaded = signals.nearestProducts(productId);
        synchronized (neighborCache) {
            neighborCache.put(productId, new CachedNeighbors(loaded, System.nanoTime()));
            if (neighborCache.size() > RELATED_CACHE_SIZE) neighborCache.pollFirstEntry();
        }
        return loaded;
    }

    private RecommendationResponse response(List<Ranked> ranked, boolean explain) {
        boolean debug = explain && environment.acceptsProfiles(Profiles.of("dev"));
        return new RecommendationResponse(ranked.stream().map(item -> ProductService.toResponse(item.product())).toList(),
            debug ? ranked.stream().map(Ranked::score).toList() : null);
    }

    private static boolean matches(String expected, String candidate) {
        return expected != null && !expected.isBlank() && expected.equals(candidate);
    }

    private static void validateLimit(int limit) {
        if (limit < 1 || limit > 12) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Số sản phẩm gợi ý phải từ 1 đến 12.");
        }
    }

    private record Ranked(Product product, Score score) {}
    private record CachedNeighbors(Map<Long, Double> scores, long cachedAt) {}
}
