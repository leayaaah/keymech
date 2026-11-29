package vn.edu.iuh.keymech.ai;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
        var mentions = new HashSet<String>();
        for (var item : products.findPublicCatalogNames()) {
            String name = RuleBasedChatbotService.normalize(item.getName());
            String brand = RuleBasedChatbotService.normalize(item.getBrand());
            WORD.matcher(name + " " + brand).results().map(result -> result.group())
                .filter(token -> token.chars().anyMatch(Character::isLetter)).forEach(terms::add);
            String normalizedName = nameWords(MODEL_SUFFIX.matcher(name).replaceFirst(""));
            if (!normalizedName.isBlank()) {
                mentions.add(normalizedName);
                MODEL_CODE.matcher(normalizedName).results().map(result -> result.group()).forEach(mentions::add);
            }
        }
        names = new Names(Set.copyOf(terms), Set.copyOf(mentions));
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

    record Names(Set<String> terms, Set<String> products) {
        boolean mentionsProduct(String answer) {
            String normalized = " " + nameWords(answer) + " ";
            return products.stream().anyMatch(name -> normalized.contains(" " + name + " "));
        }
    }

    private record ParsedSpecs(String raw, JsonNode value) {}
}
