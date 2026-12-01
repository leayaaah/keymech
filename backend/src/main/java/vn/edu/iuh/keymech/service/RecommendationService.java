package vn.edu.iuh.keymech.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import tools.jackson.databind.ObjectMapper;
import vn.edu.iuh.keymech.dto.product.RecommendationResponse;
import vn.edu.iuh.keymech.dto.product.RecommendationResponse.Score;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.repository.ProductRepository;
import vn.edu.iuh.keymech.repository.RecommendationRepository;
import vn.edu.iuh.keymech.repository.RecommendationRepository.Affinity;

import static vn.edu.iuh.keymech.model.enums.VisibilityStatus.ACTIVE;

@Service
@Slf4j
@Transactional(readOnly = true)
public class RecommendationService {
    private static final long RELATED_TTL = Duration.ofMinutes(5).toNanos();
    private static final int RELATED_CACHE_SIZE = 256;
    private static final double CHAT_SIMILARITY = 0.65;
    private static final int VECTOR_DIMENSIONS = 768;
    private static final Affinity NO_AFFINITY = new Affinity(0, 0);
    private static final Comparator<Ranked> BY_SCORE = Comparator
        .comparingDouble((Ranked item) -> item.score().total()).reversed()
        .thenComparing(item -> item.product().getId());

    private final ProductRepository products;
    private final RecommendationRepository signals;
    private final CustomCatalogService customCatalog;
    private final Environment environment;
    private final ChatProductRepository chatProducts;
    private final ObjectMapper json;
    private final LinkedHashMap<Long, CachedNeighbors> neighborCache = new LinkedHashMap<>(16, 0.75f, true);

    public RecommendationService(ProductRepository products, RecommendationRepository signals,
                                 CustomCatalogService customCatalog, Environment environment,
                                 ChatProductRepository chatProducts, ObjectMapper json) {
        this.products = products;
        this.signals = signals;
        this.customCatalog = customCatalog;
        this.environment = environment;
        this.chatProducts = chatProducts;
        this.json = json;
    }

    public RecommendationResponse featured(int limit, boolean explain, Long customerId) {
        validateLimit(limit);
        var catalog = products.findVisibleForRecommendations(ACTIVE);
        Map<Long, Double> popularity = signals.popularity();
        Map<Long, Double> interest = customerId == null ? Map.of() : customerInterest(customerId);
        double max = catalog.stream().mapToDouble(p -> popularity.getOrDefault(p.getId(), 0.0)).max().orElse(0.0);
        var ranked = catalog.stream().map(product -> {
            double normalized = max == 0 ? 0 : popularity.getOrDefault(product.getId(), 0.0) / max;
            Double cosine = interest.get(product.getId());
            double personal = cosine == null ? 0 : 0.30 * Math.max(0, cosine);
            return rank(product, cosine, 0, 0, 0, 0, 0, interest.isEmpty() ? normalized : 0.70 * normalized,
                personal, 0, 0);
        }).sorted(BY_SCORE).toList();
        if (max == 0 && interest.isEmpty()) return response(ranked.stream().limit(limit).toList(), explain);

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
        Map<Long, Affinity> affinities = signals.affinities(productId);
        Set<Long> compatible = customCatalog.compatibleParts(source, candidates);
        boolean kit = "kit-ban-phim".equals(source.getCategory().getSlug());
        var ranked = new ArrayList<Ranked>();
        for (Product p : candidates) {
            boolean matchesKit = compatible.contains(p.getId());
            boolean sameCategory = source.getCategory().getId().equals(p.getCategory().getId());
            if (kit && !matchesKit && !sameCategory) continue;
            Double cosine = neighbors.get(p.getId());
            if (cosine == null && !matchesKit) continue;
            ranked.add(relatedRank(source, p, cosine, matchesKit, affinities.getOrDefault(p.getId(), NO_AFFINITY)));
        }
        ranked.sort(BY_SCORE);

        Set<Long> seen = new HashSet<>();
        ranked.forEach(item -> seen.add(item.product().getId()));
        if (ranked.size() < limit) {
            fallback(source, catalog).stream()
                .filter(p -> !kit || p.getCategory().getId().equals(source.getCategory().getId()))
                .filter(p -> !seen.contains(p.getId()))
                .map(p -> relatedRank(source, p, null, false, NO_AFFINITY))
                .sorted(Comparator.comparingDouble((Ranked item) -> item.score().switchType()).reversed()
                    .thenComparing(item -> item.product().getId()))
                .forEach(ranked::add);
        }
        return response(ranked.stream()
            .sorted(Comparator.comparing(item -> item.product().getStockQuantity() <= 0))
            .limit(limit).toList(), explain);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<Long> findChatProducts(String query, List<Long> eligibleIds, VectorStore store) {
        if (eligibleIds.isEmpty()) return List.of();
        var filters = new FilterExpressionBuilder();
        var productFilter = filters.and(filters.eq("type", "PRODUCT"), filters.eq("status", "ACTIVE"));
        productFilter = filters.and(productFilter, filters.in("productId", eligibleIds.toArray()));
        var results = store.similaritySearch(SearchRequest.builder().query(query).topK(8)
            .similarityThreshold(CHAT_SIMILARITY).filterExpression(productFilter.build()).build());
        if (log.isDebugEnabled()) {
            log.debug("Chatbot similarity PRODUCT (ngưỡng {}): {}", CHAT_SIMILARITY,
                results.stream().map(Document::getScore).toList());
        }
        return results.stream().map(item -> item.getMetadata().get("productId")).filter(Number.class::isInstance)
            .map(Number.class::cast).map(Number::longValue).distinct().toList();
    }

    public List<Product> visibleChatProducts(List<Long> ids, Predicate<Product> eligibility) {
        if (ids.isEmpty()) return List.of();
        var byId = chatProducts.findPublicProductsByIds(ids).stream().filter(eligibility)
            .collect(Collectors.toMap(Product::getId, product -> product));
        return ids.stream().filter(byId::containsKey).map(byId::get).limit(3).toList();
    }

    private Map<Long, Double> customerInterest(long customerId) {
        double[] summed = new double[VECTOR_DIMENSIONS];
        int count = 0;
        for (String vector : signals.recentProductVectors(customerId)) {
            var values = json.readTree(vector);
            if (!values.isArray() || values.size() != VECTOR_DIMENSIONS) continue;
            for (int i = 0; i < summed.length; i++) summed[i] += values.get(i).asDouble();
            count++;
        }
        if (count == 0 || Arrays.stream(summed).allMatch(value -> value == 0.0)) return Map.of();
        for (int i = 0; i < summed.length; i++) summed[i] /= count;
        return signals.interestSimilarity(Arrays.toString(summed));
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

    private Ranked relatedRank(Product source, Product product, Double cosine, boolean compatible, Affinity affinity) {
        double layout = matches(source.getLayout(), product.getLayout()) ? 0.15 : 0;
        double switchType = matches(source.getSwitchType(), product.getSwitchType()) ? 0.10 : 0;
        double sameCategory = source.getCategory().getId().equals(product.getCategory().getId()) ? 0.20 : 0;
        double coView = 0.12 * Math.min(affinity.coView(), 3) / 3;
        double coPurchase = 0.18 * Math.min(affinity.coPurchase(), 3) / 3;
        return rank(product, cosine, cosine == null ? 0 : cosine, layout, switchType, sameCategory, compatible ? 1.5 : 0, 0, 0,
            coView, coPurchase);
    }

    private Ranked rank(Product product, Double cosine, double cosineScore, double layout, double switchType,
                        double category, double compatibility, double popularity,
                        double personalization, double coView, double coPurchase) {
        double stockPenalty = product.getStockQuantity() <= 0 ? 4 : 0;
        double total = cosineScore + layout + switchType + category
            + compatibility + popularity + personalization + coView + coPurchase - stockPenalty;
        return new Ranked(product, new Score(product.getId(), cosine, layout, switchType, category,
            compatibility, popularity, personalization, coView, coPurchase, stockPenalty, total));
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
