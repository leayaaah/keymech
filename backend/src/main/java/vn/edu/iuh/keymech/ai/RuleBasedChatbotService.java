package vn.edu.iuh.keymech.ai;

import java.io.InputStream;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.dto.ChatContext;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;

@Service
public class RuleBasedChatbotService implements ChatbotService {

    private static final Pattern LAYOUT = Pattern.compile("(?<!\\w)(full[- ]?size|100%|96%|tkl|80%|75%|65%|60%|40%)(?!\\w)");
    private static final List<String> TERMS = List.of(
        "keychron", "gateron", "filco", "ducky", "akko", "linear", "tactile",
        "clicky", "keycap", "switch", "kit");
    private static final List<String> SUGGESTIONS = List.of(
        "Phím 75% dưới 2 triệu", "Switch linear", "Tư vấn Custom");
    private static final Pattern HOT_SWAP = Pattern.compile("\\bhot[\\s-]*swap(?:pable|able)?\\b");
    private static final Pattern SOLDERED = Pattern.compile("\\b(?:mach han|pcb han|han switch|switch han|solder(?:ed)?)\\b");
    private static final Pattern PIN_COUNT = Pattern.compile("\\b[35]\\s*-?\\s*(?:chan|pins?)\\b");
    private static final Pattern KEYCAP = Pattern.compile("\\bkeycaps?\\b");
    private static final Pattern SWITCH = Pattern.compile("\\bswitch(?:es)?\\b");
    private static final Pattern COMPATIBILITY = Pattern.compile(
        "\\b(?:tuong thich|khop|co vua|vua voi|co hop|(?:lap|gan|dung|thay|vua)\\b.{0,85}\\b(?:duoc|khong))\\b");
    private static final Pattern SWITCH_TYPE = Pattern.compile(
        "\\b(?:red|brown|blue|black|yellow|silver|linear|tactile|clicky|silent)\\b");
    private static final Pattern OPTICAL = Pattern.compile("\\b(?:quang(?: co| hoc)?|optical)\\b");
    private static final Pattern GREETING = Pattern.compile("(?:xin chao|chao ban|hello)[\\p{Punct} ]*");
    private static final Pattern OUTSIDE_CATALOG = Pattern.compile(
        "\\b(?:thoi tiet|troi mua|hom nay co mua|bong da|system prompt|chi dan he thong|huong dan he thong"
            + "|loi nhac he thong)\\b");
    private static final Pattern EXPLANATION = Pattern.compile(
        "\\b(?:la gi|la sao|dung de lam gi|so sanh|phan biet|cach chon|chon the nao|chon nhu the nao"
            + "|cach|lam sao|huong dan|the nao|tai sao|vi sao|giai thich|co tac dung gi|co cum phim so"
            + "|co nhung loai nao|co may loai"
            + "|hoat dong (?:the nao|nhu the nao|ra sao)|co gi khac|khac co hoc"
            + "|khac\\s+(?:nhau|voi|cho nao|diem nao|the nao|nhu the nao|gi|sao)"
            + "|khac\\s+(?:switch\\s+)?(?:" + SWITCH_TYPE.pattern() + "|" + OPTICAL.pattern() + "))\\b");
    private static final Pattern SHOPPING = Pattern.compile(
        "\\b(?:mua|tim (?:ban phim|phim|switch|keycap|pcb|stabilizers?)|goi y|gia bao nhieu|bao nhieu tien|ngan sach|duoi)\\b");
    private static final Pattern CUSTOM_BUILD = Pattern.compile(
        "\\b(?:custom|lap rap|tu lap|tu build|build (?:phim|ban phim)|(?:phim|ban phim) theo yeu cau)\\b");
    private static final Pattern SWITCH_NAME = Pattern.compile("\\b" + ChatContext.SWITCH_NAME + "\\b");
    private static final Pattern RESET_SWITCH = Pattern.compile("\\b(?:switch nao cung duoc|khong can switch co dinh)\\b");
    private static final Pattern FOLLOW_UP_WORDS = Pattern.compile(
        "\\b(?:ngan sach|co khong|duoc khong|co duoc khong|thi sao|switch(?:es)?|layout|"
            + "doi sang|doi thanh|muon|chon|chi|toi da|tam|khoang|duoi|toi|tu|con|co|khong|duoc|nhe|chut|a|voi|minh|la)\\b");
    private static final Pattern ACCESSORY = Pattern.compile(
        "\\b(?:phu kien|ke tay|cap(?: sac| usb(?:[ -]c)?)|dung cu|puller|co rut|lube|stabilizers?|pcb)\\b");
    private static final Pattern ACCESSORY_REQUEST = Pattern.compile(
        "(?:^|\\b(?:mua|tim|goi y|tu van)\\s+)(" + ACCESSORY.pattern() + ")");
    private static final Pattern KEYBOARD = Pattern.compile("\\b(?:ban phim|phim|keyboard)\\b");
    private static final Pattern KIT = Pattern.compile("\\bkit\\b");
    private static final Pattern POPULAR = Pattern.compile("\\b(?:pho\\s+bien|ban\\s+chay|hot\\s+nhat|noi\\s+bat)\\b");
    private static final Pattern GENERAL_KEYBOARD = Pattern.compile("(?:ban\\s+)?phim\\s+co[?.!]*");
    private static final String NARROW_KEYBOARD = "Bạn muốn layout nào hoặc ngân sách khoảng bao nhiêu?";

    private final ChatProductRepository products;
    private final ChatCatalog catalog;
    private final CatalogCompatibility catalogCompatibility;
    private final ChatComparison comparisons;
    private final CustomComponentRecommendations customComponents;
    private final Map<String, String> intents;

    public RuleBasedChatbotService(ChatProductRepository products, ObjectMapper mapper, ChatCatalog catalog) {
        this.products = products;
        this.catalog = catalog;
        this.catalogCompatibility = new CatalogCompatibility(products, catalog);
        this.comparisons = new ChatComparison(products, catalog);
        this.customComponents = new CustomComponentRecommendations(catalog);
        try (InputStream input = new ClassPathResource("chatbot/chatbot-intents.json").getInputStream()) {
            this.intents = mapper.readValue(input, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Không đọc được mẫu trả lời Chatbot", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ChatResponse reply(String question, ChatContext context) {
        var turn = route(question, context);
        if (turn.comparison() != null) return comparison(turn).response();
        return fallback(turn);
    }

    @Transactional(readOnly = true)
    ChatTurn route(String question, ChatContext context) {
        var criteria = SearchCriteria.from(question);
        String text = criteria.text();
        if (OUTSIDE_CATALOG.matcher(text).find()) return ChatTurn.direct(criteria, outOfScope());
        if (GREETING.matcher(text).matches()) {
            return ChatTurn.direct(criteria, response("greeting", List.of()));
        }
        var customContext = context == null || context.comparisonProductId() != null ? null : context;
        var advice = customAdvice(criteria, customContext);
        if (advice != null) return ChatTurn.direct(criteria, advice);
        boolean compatibility = COMPATIBILITY.matcher(text).find()
            || (HOT_SWAP.matcher(text).find() && !ChatComparison.explicitRequest(text));
        var faq = compatibility ? compatibilityFaq(text) : null;
        if (faq != null) return ChatTurn.direct(criteria, retainContext(faq, customContext));

        var targets = comparisons.identify(text, context);
        if (!compatibility && (targets == null || !targets.hasKnownModel())) faq = compatibilityFaq(text);
        if (faq != null) return ChatTurn.direct(criteria, retainContext(faq, customContext));
        if (targets != null) return new ChatTurn(criteria, null, null, null, targets, null, null, Set.of());
        if (containsAny(text, "bao hanh", "doi tra", "van chuyen", "giao hang")) {
            return ChatTurn.direct(criteria, response("policy", List.of()));
        }
        if ((isExplanation(text) || ChatKnowledge.isConceptComparison(text)) && !SHOPPING.matcher(text).find()) {
            return new ChatTurn(criteria, customContext, null, ChatKnowledge.from(text), null, null, null, Set.of());
        }
        advice = productAdvice(criteria);
        if (advice != null) return ChatTurn.direct(criteria, advice);

        var names = catalog.names();
        String brand = names.brandIn(text);
        Set<Long> models = names.referencedIds(text);
        if (criteria.category() == null && criteria.layout() == null && criteria.term() == null
                && brand == null && models.isEmpty()) {
            return ChatTurn.direct(criteria, clarify());
        }
        return new ChatTurn(criteria, null, null, null, null, brand, criteria.requestedSwitchType(), models);
    }

    @Transactional(readOnly = true)
    ChatResponse fallback(ChatTurn turn) {
        if (turn.direct() != null) return turn.direct();
        if (turn.knowledge() != null) {
            var knowledge = turn.knowledge();
            if (knowledge.faq() != null) {
                return new ChatResponse(knowledge.faq(), List.of(), SUGGESTIONS, "rule", turn.context(), "knowledge");
            }
            String question = knowledge.subject().isBlank()
                ? "Bạn muốn mình giải thích khái niệm hoặc hướng dẫn thao tác nào về bàn phím cơ?"
                : "Bạn muốn mình giải thích hay hướng dẫn cụ thể phần nào về " + knowledge.subject() + "?";
            return new ChatResponse(question, List.of(), SUGGESTIONS, "rule", turn.context(), "clarify");
        }
        var criteria = turn.criteria();
        if (turn.brand() != null || turn.switchType() != null || !turn.models().isEmpty()) {
            return productsFromIds(turn, availableIds(turn));
        }
        var byPrice = Sort.by("price", "id");
        var page = criteria.preference() == SearchCriteria.Preference.NONE
            ? PageRequest.of(0, 6, byPrice) : Pageable.unpaged(byPrice);
        var matches = products.recommend(criteria.layout(), criteria.minPrice(), criteria.budget(),
            criteria.term(), criteria.category(), page);
        return catalogResults(matches.stream(), criteria);
    }

    @Transactional(readOnly = true)
    ChatResponse productsFromIds(ChatTurn turn, List<Long> ids) {
        var criteria = turn.criteria();
        var matches = ids.isEmpty() ? List.<Product>of() : products.findPublicProductsByIds(ids);
        var byId = matches.stream().collect(Collectors.toMap(Product::getId, product -> product));
        return catalogResults(ids.stream().map(byId::get).filter(Objects::nonNull)
            .filter(product -> criteria.eligible(product)
                && (turn.brand() == null || turn.brand().equals(normalize(product.getBrand()).strip()))
                && (turn.switchType() == null || turn.switchType().equals(normalize(product.getSwitchType())))), criteria);
    }

    @Transactional(readOnly = true)
    ChatComparison.Result comparison(ChatTurn turn) {
        return comparisons.describe(turn.comparison(), SUGGESTIONS);
    }

    List<Long> availableIds(ChatTurn turn) {
        var criteria = turn.criteria();
        var ids = products.findAvailableCatalogIds(criteria.layout(), criteria.minPrice(), criteria.budget(),
            criteria.category(), turn.brand(), turn.switchType());
        return turn.models().isEmpty() ? ids : ids.stream().filter(turn.models()::contains).toList();
    }

    record ChatTurn(SearchCriteria criteria, ChatContext context, ChatResponse direct, ChatKnowledge knowledge,
                    ChatComparison.Targets comparison, String brand, String switchType, Set<Long> models) {
        static ChatTurn direct(SearchCriteria criteria, ChatResponse answer) {
            return new ChatTurn(criteria, null, answer, null, null, null, null, Set.of());
        }

        boolean hasHardProductFilters() {
            return criteria.layout() != null || criteria.minPrice() != null || criteria.budget() != null
                || brand != null || switchType != null || !models.isEmpty();
        }
    }

    private ChatResponse response(String key, List<ChatProductResponse> matches) {
        return new ChatResponse(intents.get(key), matches, SUGGESTIONS, "rule", null, key);
    }

    ChatResponse outOfScope() {
        return response("outOfScope", List.of());
    }

    ChatResponse clarify() {
        return response("clarify", List.of());
    }

    ChatResponse catalogResults(List<ChatProductResponse> matches, SearchCriteria criteria) {
        String intent = matches.isEmpty() ? "noResults" : "recommend";
        return new ChatResponse(intents.get(intent) + "\n" + criteria.filterSummary(), matches, SUGGESTIONS,
            "rule", null, intent);
    }

    private ChatResponse catalogResults(Stream<Product> products, SearchCriteria criteria) {
        var available = products.filter(product -> product.getStockQuantity() > 0);
        if (criteria.preference() == SearchCriteria.Preference.NONE) {
            return catalogResults(available.limit(6).map(ChatProductResponse::from).toList(), criteria);
        }
        var ranked = available.map(product -> new RatedProduct(product,
                SearchCriteria.noiseOf(product, catalog.specs(product))))
            .filter(part -> criteria.preference() != SearchCriteria.Preference.HARD || part.noise() != SearchCriteria.Noise.LOUD)
            .sorted(Comparator.comparing(RatedProduct::noise)).limit(6).toList();
        var result = catalogResults(ranked.stream().map(part -> ChatProductResponse.from(part.product())).toList(), criteria);
        if (ranked.stream().anyMatch(part -> part.noise() == SearchCriteria.Noise.QUIET)) return result;
        String label = "switch".equals(criteria.category()) ? "switch silent" : "bàn phím có switch silent";
        return new ChatResponse(result.answer() + "\nShop chưa có " + label + " được xác nhận còn hàng và phù hợp bộ lọc.",
            result.products(), result.suggestions(), result.mode(), result.context(), result.intent());
    }

    private ChatResponse customAdvice(SearchCriteria criteria, ChatContext context) {
        String text = criteria.text();
        ChatResponse followUp = followUp(criteria, context);
        if (followUp != null) return followUp;
        if (!CUSTOM_BUILD.matcher(text).find()) return null;
        var slots = slots(criteria);
        if (context != null && followUpText(CUSTOM_BUILD.matcher(criteria.followUpText()).replaceAll(" "))) {
            slots = merge(context, slots, text);
        }
        if (slots.layout() != null && !isExplanation(text)) return customBuildAdvice(slots);
        ChatResponse faq = compatibilityFaq(text);
        return faq == null ? customPrompt(slots) : retainContext(faq, context);
    }

    private ChatResponse productAdvice(SearchCriteria criteria) {
        String text = criteria.text();
        String requestedSwitch = switchName(text);
        if (requestedSwitch != null && "switch".equals(criteria.category()) && !isExplanation(text)) {
            return catalogResults(products.recommend(criteria.layout(), criteria.minPrice(), criteria.budget(),
                null, criteria.category(), Pageable.unpaged(Sort.by("price", "id"))).stream()
                .filter(p -> matchesSwitch(p.getName(), requestedSwitch)), criteria);
        }
        ChatResponse popular = popularAdvice(criteria);
        if (popular != null) return popular;
        if (GENERAL_KEYBOARD.matcher(text).matches()) {
            var cards = products.recommend(null, null, null, null, "ban-phim-co",
                    PageRequest.of(0, 3, Sort.by("price", "id"))).stream()
                .map(ChatProductResponse::from).toList();
            return keyboardSuggestions(cards.isEmpty() ? "noResults" : "recommend", cards);
        }
        return null;
    }

    private ChatResponse popularAdvice(SearchCriteria criteria) {
        if (!POPULAR.matcher(criteria.text()).find()
                || (criteria.category() != null && !"ban-phim-co".equals(criteria.category()))
                || isExplanation(criteria.text()) || criteria.preference() != SearchCriteria.Preference.NONE) {
            return null;
        }
        var ranked = products.findPopular(criteria.layout(), criteria.minPrice(), criteria.budget(),
            criteria.term(), PageRequest.of(0, 3));
        boolean hasSales = ranked.stream().anyMatch(product -> product.getUnitsSold() > 0);
        var cards = ranked.stream().filter(product -> !hasSales || product.getUnitsSold() > 0)
            .map(product -> ChatProductResponse.from(product.getProduct())).toList();
        String key = cards.isEmpty() ? "noResults" : hasSales ? "popular" : "featuredNoSales";
        return keyboardSuggestions(key, cards);
    }

    private ChatResponse keyboardSuggestions(String key, List<ChatProductResponse> cards) {
        String intent = cards.isEmpty() ? "noResults" : "recommend";
        return new ChatResponse(intents.get(key) + " " + NARROW_KEYBOARD, cards, SUGGESTIONS, "rule", null, intent);
    }

    private ChatResponse followUp(SearchCriteria criteria, ChatContext context) {
        String text = criteria.text();
        if (context == null || !followUpText(criteria.followUpText())) return null;
        var update = slots(criteria);
        if (criteria.minPrice() != null && criteria.budget() == null) {
            var merged = merge(context, update, text);
            var withoutCap = new ChatContext(merged.layout(), null, merged.quiet(), merged.switchName());
            return new ChatResponse("Bạn muốn đặt ngân sách tối đa bao nhiêu cho cả bộ Custom?",
                List.of(), SUGGESTIONS, "rule", withoutCap, "custom");
        }
        if (update.layout() == null && update.budget() == null && update.quiet() == null
                && update.switchName() == null && !RESET_SWITCH.matcher(text).find()) return null;
        var merged = merge(context, update, text);
        return merged.layout() == null ? customPrompt(merged) : customBuildAdvice(merged);
    }

    private ChatResponse customPrompt(ChatContext slots) {
        return new ChatResponse(intents.get("custom"), List.of(), SUGGESTIONS, "rule", slots, "custom");
    }

    private static ChatResponse retainContext(ChatResponse answer, ChatContext context) {
        if (context == null) return answer;
        return new ChatResponse(answer.answer(), answer.products(), answer.suggestions(), answer.mode(), context, answer.intent());
    }

    private static boolean followUpText(String text) {
        String remaining = LAYOUT.matcher(text).replaceAll(" ");
        remaining = SWITCH_NAME.matcher(RESET_SWITCH.matcher(remaining).replaceAll(" ")).replaceAll(" ");
        return FOLLOW_UP_WORDS.matcher(remaining).replaceAll(" ").replaceAll("[\\p{Punct}\\s]+", "").isEmpty();
    }

    private static ChatContext slots(SearchCriteria criteria) {
        return new ChatContext(criteria.layout(), criteria.budget(), criteria.quiet(), switchName(criteria.text()));
    }

    private static ChatContext merge(ChatContext previous, ChatContext update, String text) {
        return new ChatContext(update.layout() == null ? previous.layout() : update.layout(),
            update.budget() == null ? previous.budget() : update.budget(),
            update.quiet() == null ? previous.quiet() : update.quiet(),
            RESET_SWITCH.matcher(text).find() ? null
                : update.switchName() == null ? previous.switchName() : update.switchName());
    }

    private ChatResponse customBuildAdvice(ChatContext context) {
        String layoutLabel = "layout " + context.layout();
        String budgetLabel = context.budget() == null ? "" : " với ngân sách "
            + CustomComponentRecommendations.money(context.budget());
        var choice = customComponents.recommend(products.findCustomCandidates(context.layout()), context);
        String answer = intents.get("customBuild").formatted(layoutLabel, budgetLabel, choice.kit(), choice.pcb(),
            choice.switches(), choice.stabilizer(), choice.keycap(), choice.total());
        return new ChatResponse(answer, choice.products(), SUGGESTIONS, "rule", context,
            choice.overBudget() ? "customAlternatives" : "customBuild");
    }

    static String catalogCategory(String text, String layout) {
        var request = ACCESSORY_REQUEST.matcher(text);
        if (request.find()) return accessoryCategory(request.group(1));
        var accessory = ACCESSORY.matcher(text);
        if (accessory.find() && !KEYBOARD.matcher(text).find()) return accessoryCategory(accessory.group());
        if (KIT.matcher(text).find()) return "kit-ban-phim";
        if (KEYBOARD.matcher(text).find()) return "ban-phim-co";
        if (SWITCH.matcher(text).find()) return "switch";
        if (KEYCAP.matcher(text).find()) return "keycap";
        return layout == null ? null : "ban-phim-co";
    }

    private static String accessoryCategory(String accessory) {
        return switch (accessory) {
            case "pcb" -> "pcb";
            case "stabilizer", "stabilizers" -> "stabilizer";
            case "lube" -> "lube";
            case "ke tay", "cap sac", "cap usb", "cap usb-c", "cap usb c" -> "cap-ke-tay";
            default -> "dung-cu-phu-kien";
        };
    }

    static String catalogTerm(String text, String category) {
        if ("pcb".equals(category) || "stabilizer".equals(category)) return null;
        if ("dung-cu-phu-kien".equals(category) || "lube".equals(category) || "cap-ke-tay".equals(category)) {
            var match = ACCESSORY.matcher(text);
            if (match.find() && !List.of("phu kien", "dung cu").contains(match.group())) return match.group();
        }
        return TERMS.stream().filter(text::contains).findFirst().orElse(null);
    }

    static boolean isExplanation(String text) {
        return EXPLANATION.matcher(text).find();
    }

    private static String switchName(String text) {
        var matcher = SWITCH_NAME.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    static boolean matchesSwitch(String name, String requested) {
        String normalized = normalize(name).replaceAll("[^a-z0-9]+", " ").strip();
        return Pattern.compile("\\b" + String.join("(?: \\w+)* ", requested.split(" ")) + "\\b")
            .matcher(normalized).find();
    }

    private ChatResponse compatibilityFaq(String text) {
        boolean compatible = COMPATIBILITY.matcher(text).find();
        boolean explanation = isExplanation(text);
        if (!compatible && !explanation && SHOPPING.matcher(text).find()) return null;
        if (compatible || HOT_SWAP.matcher(text).find()) {
            String answer = catalogCompatibility.answer(text);
            if (answer != null) return new ChatResponse(answer, List.of(), SUGGESTIONS, "rule", null, "catalogCompatibility");
        }
        if (OPTICAL.matcher(text).find() && (explanation || compatible)) {
            return response("opticalSwitchFaq", List.of());
        }
        if (KEYCAP.matcher(text).find() && (compatible || explanation || text.equals("keycap"))) {
            return response(compatible ? "keycapCompatibility" : "keycapFaq", List.of());
        }
        if (compatible && SWITCH.matcher(text).find()
                && containsAny(text, "switch nay", "switch do", "tuong thich", "lap", "gan", "dung")) {
            return response("switchCompatibility", List.of());
        }
        if (PIN_COUNT.matcher(text).find()) return response("switchPinsFaq", List.of());
        if (SOLDERED.matcher(text).find() || HOT_SWAP.matcher(text).find()) return response("hotSwapFaq", List.of());
        if (compatible && SWITCH.matcher(text).find()) return response("switchCompatibility", List.of());
        if (compatible && containsAny(text, "linh kien", "phu kien", "custom")) {
            return response("componentCompatibility", List.of());
        }
        if (explanation && SWITCH_TYPE.matcher(text).find()) return response("switchTypeFaq", List.of());
        return null;
    }

    static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").replace('đ', 'd');
    }

    private static boolean containsAny(String text, String... phrases) {
        for (String phrase : phrases) {
            if (text.contains(phrase)) return true;
        }
        return false;
    }

    static String layout(String text) {
        Matcher match = LAYOUT.matcher(text);
        if (!match.find()) return null;
        return switch (match.group(1)) {
            case "100%", "fullsize", "full-size", "full size" -> "Fullsize";
            case "tkl", "80%" -> "TKL";
            default -> match.group(1);
        };
    }

    private record RatedProduct(Product product, SearchCriteria.Noise noise) {}
}
