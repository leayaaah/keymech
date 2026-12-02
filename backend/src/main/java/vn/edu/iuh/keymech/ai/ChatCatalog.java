package vn.edu.iuh.keymech.ai;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.iuh.keymech.event.ProductChangedEvent;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.util.ProductSpecifications;

@Component
final class ChatCatalog {
    private static final long NAME_TTL = Duration.ofMinutes(1).toNanos();
    static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}%]+");
    private static final Pattern MODEL_SUFFIX = Pattern.compile(
        "(?:\\s*\\((?:goi|pack)\\s+\\d+\\)|\\s+(?:\\d{2,3}%|tkl|fullsize))$");
    private static final Pattern MODEL_CODE = Pattern.compile("\\b[a-z]+\\d+[a-z0-9]*\\b");
    private final ChatProductRepository products;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<Long, ParsedSpecs> specsById = new ConcurrentHashMap<>();
    private Names names;
    private long expiresAt;

    ChatCatalog(ChatProductRepository products, ObjectMapper mapper) {
        this.products = products;
        this.mapper = mapper;
    }

    synchronized Names names() {
        long now = System.nanoTime();
        if (names != null && now - expiresAt < 0) return names;
        var terms = new HashSet<String>();
        var brands = new HashSet<String>();
        var mentions = new HashMap<String, Set<Long>>();
        for (var item : products.findPublicCatalogNames()) {
            String name = RuleBasedChatbotService.normalize(item.getName());
            String brand = RuleBasedChatbotService.normalize(item.getBrand()).strip();
            if (!brand.isBlank()) brands.add(brand);
            WORD.matcher(name + " " + brand).results().map(result -> result.group())
                .filter(token -> token.chars().anyMatch(Character::isLetter)).forEach(terms::add);
            String normalizedName = nameWords(MODEL_SUFFIX.matcher(name).replaceFirst(""));
            if (!normalizedName.isBlank()) {
                addName(mentions, normalizedName, item.getId());
                MODEL_CODE.matcher(normalizedName).results().forEach(result -> {
                    addName(mentions, result.group(), item.getId());
                    addName(mentions, normalizedName.substring(result.start()), item.getId());
                });
            }
        }
        mentions.replaceAll((name, ids) -> Set.copyOf(ids));
        names = new Names(Set.copyOf(terms), Map.copyOf(mentions), Set.copyOf(brands));
        expiresAt = now + NAME_TTL;
        return names;
    }

    JsonNode specs(Product product) {
        String raw = product.getSpecs();
        return specsById.compute(product.getId(), (id, current) -> {
            if (current != null && Objects.equals(current.raw(), raw)) return current;
            return new ParsedSpecs(raw, ProductSpecifications.read(mapper, raw));
        }).value();
    }

    @TransactionalEventListener
    synchronized void onProductChanged(ProductChangedEvent event) {
        names = null;
        specsById.remove(event.getProductId());
    }

    private static String nameWords(String text) {
        return RuleBasedChatbotService.normalize(text).replaceAll("[^a-z0-9]+", " ").strip();
    }

    private static void addName(Map<String, Set<Long>> names, String alias, Long id) {
        names.computeIfAbsent(alias, ignored -> new HashSet<>()).add(id);
    }

    record Names(Set<String> terms, Map<String, Set<Long>> products, Set<String> brands) {
        String brandIn(String text) {
            String words = " " + nameWords(text) + " ";
            return brands.stream().filter(brand -> words.contains(" " + nameWords(brand) + " "))
                .max(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).orElse(null);
        }

        boolean mentionsProduct(String answer) {
            String normalized = " " + nameWords(answer) + " ";
            return products.keySet().stream().anyMatch(name -> normalized.contains(" " + name + " "));
        }

        Set<Long> referencedIds(String question) {
            return referencedModelGroups(question).stream().flatMap(Set::stream).collect(Collectors.toUnmodifiableSet());
        }

        List<Set<Long>> referencedModelGroups(String question) {
            String normalized = " " + nameWords(question) + " ";
            var hits = new ArrayList<Reference>();
            products.forEach((name, ids) -> {
                String word = " " + name + " ";
                for (int start = normalized.indexOf(word); start >= 0; start = normalized.indexOf(word, start + 1)) {
                    hits.add(new Reference(start, start + word.length(), ids));
                }
            });
            return hits.stream().filter(hit -> hits.stream().noneMatch(other -> other.contains(hit)))
                .sorted(Comparator.comparingInt(Reference::start)).map(Reference::ids).toList();
        }
    }

    private record Reference(int start, int end, Set<Long> ids) {
        boolean contains(Reference other) {
            return start <= other.start && end >= other.end && (start < other.start || end > other.end);
        }
    }

    private record ParsedSpecs(String raw, JsonNode value) {}
}
