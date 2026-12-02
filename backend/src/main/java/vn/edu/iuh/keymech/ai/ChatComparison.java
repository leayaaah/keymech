package vn.edu.iuh.keymech.ai;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import vn.edu.iuh.keymech.dto.ChatContext;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;

final class ChatComparison {
    private static final Pattern PAIR = Pattern.compile("\\b(?:vs\\.?|versus|voi|hay|khac(?: voi)?)\\s+");
    private static final Pattern EXPLICIT = Pattern.compile("\\b(?:so sanh|doi chieu|khac gi|khac nhau)\\b");
    private static final Pattern AND = Pattern.compile("\\bva\\s+");
    private static final Pattern MODEL = Pattern.compile("\\b[a-z]{1,12}\\d{1,6}[a-z0-9]*\\b");
    private static final Pattern BARE_REQUEST = Pattern.compile(
        "^(?:so sanh|doi chieu)(?:\\s+(?:giup|minh|toi|em|cho|voi|nhe|hai|mau|ban|phim))*[?.!]*$");
    private static final Pattern FOLLOW_UP = Pattern.compile(
        "^(?:(?:so )?voi )?[a-z0-9%+(). -]+[?!]?$");
    private static final Pattern NEW_REQUEST = Pattern.compile(
        "\\b(?:cach|la gi|tai sao|the nao|huong dan|tieng viet|mua|tim|goi y|tu van|ngan sach|duoi|gia|bao nhieu)\\b");

    private final ChatProductRepository products;
    private final ChatCatalog catalog;

    ChatComparison(ChatProductRepository products, ChatCatalog catalog) {
        this.products = products;
        this.catalog = catalog;
    }

    static boolean explicitRequest(String text) {
        return EXPLICIT.matcher(text).find();
    }

    Targets identify(String text, ChatContext context) {
        boolean explicit = explicitRequest(text);
        var separator = PAIR.matcher(text);
        boolean split = separator.find();
        if (!explicit && !split && (context == null || context.comparisonProductId() == null)) return null;

        var names = catalog.names();
        var references = names.referencedModelGroups(text).stream().distinct().toList();
        boolean hasModel = !references.isEmpty() || MODEL.matcher(text).find();
        if (!explicit && context != null && context.comparisonProductId() != null
                && hasModel && !NEW_REQUEST.matcher(text).find()
                && FOLLOW_UP.matcher(text).matches() && text.split("\\s+").length <= 6
                && references.size() <= 1) {
            return new Targets(Set.of(context.comparisonProductId()), names.referencedIds(text), true, text);
        }

        if (references.size() > 2) return new Targets(Set.of(), Set.of(), false, "");
        if (!hasModel && ChatKnowledge.isConceptComparison(text)) return null;
        if (!split && explicit) {
            separator = AND.matcher(text);
            split = separator.find();
        }
        if (!hasModel && !split && !BARE_REQUEST.matcher(text).matches()) return null;
        if (split) {
            String first = text.substring(0, separator.start());
            String second = text.substring(separator.end());
            Set<Long> left = names.referencedIds(first);
            Set<Long> right = names.referencedIds(second);
            boolean explicitPair = separator.group().startsWith("vs") || separator.group().startsWith("versus");
            if (explicit || (explicitPair && hasModel) || (!left.isEmpty() && !right.isEmpty())
                    || (MODEL.matcher(first).find() && MODEL.matcher(second).find())) {
                boolean supplied = !right.isEmpty() || MODEL.matcher(second).find()
                    || (explicit || explicitPair) && !NEW_REQUEST.matcher(second).find()
                        && !second.matches("(?:gi|nhau|sao|the nao|cho nao)[?.!]*");
                if (supplied || !left.isEmpty()) {
                    return new Targets(left, right, supplied, left.isEmpty() ? first : second);
                }
            }
        }
        if (references.size() == 2) return new Targets(references.getFirst(), references.getLast(), true, "");
        if (!explicit) return null;
        Set<Long> first = references.isEmpty() ? Set.of() : references.getFirst();
        return new Targets(first, Set.of(), false, "");
    }

    Result describe(Targets targets, List<String> suggestions) {
        var ids = Stream.concat(targets.first().stream(), targets.second().stream()).distinct().toList();
        Map<Long, Product> live = ids.isEmpty() ? Map.of() : products.findPublicProductsByIds(ids).stream()
            .collect(Collectors.toMap(Product::getId, product -> product));
        List<Product> first = load(targets.first(), live);
        List<Product> second = load(targets.second(), live);
        if (first.size() > 1 || second.size() > 1) {
            List<Product> variants = first.size() > 1 ? first : second;
            Product confirmed = only(first.size() > 1 ? second : first);
            return result("Mã này khớp nhiều mẫu. Bạn muốn so sánh với mẫu nào trong các mẫu sau? "
                + variants.stream().limit(4).map(Product::getName).collect(Collectors.joining(", ")) + ".",
                List.of(), suggestions, pending(confirmed), "", "");
        }
        Product left = only(first);
        Product right = only(second);
        if (left != null && right != null && left.getId().equals(right.getId())) {
            return result("Hai tên bạn nêu cùng chỉ mẫu " + left.getName() + ". Bạn muốn so với mẫu nào khác?",
                List.of(), suggestions, pending(left), "", "");
        }
        if (left != null && right != null) {
            String facts = "Mẫu 1: " + specifications(left) + "\nMẫu 2: " + specifications(right);
            String answer = "So sánh theo thông số của shop\n" + describeProduct(left) + "\n" + describeProduct(right);
            return result(answer, List.of(left, right), suggestions, null, facts, "");
        }
        Product confirmed = left != null ? left : right;
        if (confirmed == null) {
            String answer = targets.secondNamed()
                ? "Mình chưa xác minh được thông số công khai của hai mẫu. Bạn gửi tên đầy đủ hoặc mã của từng mẫu nhé."
                : "Bạn muốn so sánh hai mẫu nào? Cho mình tên đầy đủ hoặc mã của từng mẫu nhé.";
            return result(answer, List.of(), suggestions, null, "", "");
        }
        String detail = targets.secondNamed()
            ? "Mình chưa xác minh được mẫu còn lại. Bạn gửi tên đầy đủ hoặc mã của mẫu đó nhé."
            : "Bạn muốn so sánh " + confirmed.getName() + " với mẫu nào?";
        List<Product> cards = targets.secondNamed() ? List.of(confirmed) : List.of();
        String answer = targets.secondNamed() ? describeProduct(confirmed)
            + ChatKnowledge.layoutFacts(confirmed.getLayout(), targets.unresolvedText()) + "\n" + detail : detail;
        String lookup = targets.secondNamed()
            ? ChatQueryText.catalogQuery(targets.unresolvedText(), catalog.names().terms()) : "";
        return result(answer, cards, suggestions, pending(confirmed), "", lookup);
    }

    private static Result result(String answer, List<Product> products, List<String> suggestions, ChatContext context,
                                 String adviceFacts, String unresolvedQuery) {
        var cards = products.stream().map(ChatProductResponse::from).toList();
        return new Result(new ChatResponse(answer, cards, suggestions, "rule", context, "compare"), adviceFacts,
            unresolvedQuery);
    }

    private static List<Product> load(Set<Long> ids, Map<Long, Product> live) {
        return ids.stream().map(live::get).filter(Objects::nonNull)
            .sorted(Comparator.comparing(Product::getName).thenComparing(Product::getId)).toList();
    }

    private static Product only(List<Product> products) {
        return products.size() == 1 ? products.getFirst() : null;
    }

    private static ChatContext pending(Product product) {
        return product == null ? null : new ChatContext(null, null, null, null, product.getId());
    }

    private String describeProduct(Product product) {
        return "- " + product.getName() + " — " + specifications(product)
            + " · " + CustomComponentRecommendations.money(product.getPrice())
            + " · " + (product.getStockQuantity() > 0 ? "Còn hàng" : "Hết hàng");
    }

    private String specifications(Product product) {
        var specs = catalog.specs(product);
        var connection = specs.path("connectivity");
        String value = connection.isString() ? connection.asString()
            : connection.isArray() ? connection.valueStream().filter(item -> item.isString())
                .map(item -> item.asString()).collect(Collectors.joining(", ")) : "";
        return "layout " + display(product.getLayout()) + " · switch " + display(product.getSwitchType())
            + " · kết nối " + display(value);
    }

    private static String display(String value) {
        return value == null || value.isBlank() ? "chưa có thông tin" : value;
    }

    record Targets(Set<Long> first, Set<Long> second, boolean secondNamed, String unresolvedText) {
        boolean hasKnownModel() {
            return !first.isEmpty() || !second.isEmpty();
        }
    }

    record Result(ChatResponse response, String adviceFacts, String unresolvedQuery) {}
}
