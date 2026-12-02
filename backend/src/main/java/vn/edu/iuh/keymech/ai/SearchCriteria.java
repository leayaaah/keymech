package vn.edu.iuh.keymech.ai;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import vn.edu.iuh.keymech.model.Product;

record SearchCriteria(String text, String category, String layout, ChatPriceRange prices,
                      String term, Preference detectedPreference) {

    private static final String QUIET = "gõ êm|gõ yên tĩnh|êm|silent|yên tĩnh|ít ồn|bớt ồn|giảm ồn|không ồn|ít tiếng";
    private static final String NO_QUIET = "không(?: cần| muốn| phải)?\\s+(?:gõ êm|gõ yên tĩnh|êm|silent|yên tĩnh)";
    private static final String OFFICE = "văn phòng";
    private static final Pattern SWITCH_TYPE = Pattern.compile("\\b(?:linear|tactile|clicky)\\b");
    private static final Pattern NEGATED_SWITCH_TYPE = Pattern.compile(
        "\\b(?:khong(?: (?:muon|can|thich|lay|chon|dung))?|tru|loai bo)\\s+(?:switch\\s+)?(?:linear|tactile|clicky)\\b");
    private static final Pattern ACCENTS = Pattern.compile("[\\p{M}đ]");
    private static final Pattern QUIET_ORIGINAL = phrase(QUIET);
    private static final Pattern NO_QUIET_ORIGINAL = phrase(NO_QUIET);
    private static final Pattern OFFICE_ORIGINAL = phrase(OFFICE);
    private static final Pattern QUIET_ASCII = phrase(RuleBasedChatbotService.normalize(QUIET));
    private static final Pattern NO_QUIET_ASCII = phrase(RuleBasedChatbotService.normalize(NO_QUIET));
    private static final Pattern OFFICE_ASCII = phrase(RuleBasedChatbotService.normalize(OFFICE));

    static SearchCriteria from(String question) {
        String text = RuleBasedChatbotService.normalize(question).strip();
        String layout = RuleBasedChatbotService.layout(text);
        String category = RuleBasedChatbotService.catalogCategory(text, layout);
        return new SearchCriteria(text, category, layout, ChatPriceRange.parse(text),
            RuleBasedChatbotService.catalogTerm(text, category), detectPreference(question, text));
    }

    Preference preference() {
        if (detectedPreference == Preference.OFF) return Preference.NONE;
        return "switch".equals(category) || "ban-phim-co".equals(category) ? detectedPreference : Preference.NONE;
    }

    Boolean quiet() {
        return switch (detectedPreference) {
            case HARD -> true;
            case OFF -> false;
            default -> null;
        };
    }

    String followUpText() {
        String remaining = prices.removeFrom(text);
        if (detectedPreference == Preference.OFF) return NO_QUIET_ASCII.matcher(remaining).replaceAll(" ");
        return detectedPreference == Preference.HARD ? QUIET_ASCII.matcher(remaining).replaceAll(" ") : remaining;
    }

    String requestedSwitchType() {
        if (!"switch".equals(category) && !"ban-phim-co".equals(category)) return null;
        if (NEGATED_SWITCH_TYPE.matcher(text).find()) return null;
        var types = SWITCH_TYPE.matcher(text).results().map(match -> match.group()).distinct().toList();
        return types.size() == 1 ? types.getFirst() : null;
    }

    BigDecimal budget() { return prices.max(); }

    BigDecimal minPrice() { return prices.inclusiveMinimum(); }

    boolean eligible(Product product) {
        String slug = product.getCategory().getSlug();
        return product.getStockQuantity() > 0
            && (category == null ? !"dung-cu-phu-kien".equals(slug) : category.equals(slug))
            && (layout == null || matchesLayout(layout, product.getLayout()))
            && prices.matches(product.getPrice());
    }

    static boolean matchesLayout(String requested, String actual) {
        return requested.equalsIgnoreCase(actual) || ("TKL".equals(requested) && "80%".equals(actual));
    }

    String filterSummary() {
        var labels = new ArrayList<String>();
        if (layout != null) labels.add("layout " + layout);
        if (prices.min() != null) labels.add((prices.aboveMin() ? "trên " : "từ ") + CustomComponentRecommendations.money(prices.min()));
        if (prices.max() != null) labels.add("tối đa " + CustomComponentRecommendations.money(prices.max()));
        labels.add("còn hàng");
        if (preference() == Preference.HARD) labels.add("ưu tiên êm, loại clicky");
        if (preference() == Preference.SOFT) labels.add("ưu tiên gõ êm cho văn phòng");
        return "Bộ lọc: " + String.join(" · ", labels) + ".";
    }

    static Noise noiseOf(Product product, JsonNode specs) {
        var silent = specs.path("silent");
        if (silent.isBoolean() && silent.asBoolean()) return Noise.QUIET;
        String type = product.getSwitchType();
        if ("Clicky".equalsIgnoreCase(type)) return Noise.LOUD;
        if ("Linear".equalsIgnoreCase(type) || "Tactile".equalsIgnoreCase(type)) return Noise.MEDIUM;
        return Noise.UNKNOWN;
    }

    private static Preference detectPreference(String question, String normalized) {
        String original = question == null ? "" : Normalizer.normalize(question, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        boolean hasAccents = ACCENTS.matcher(Normalizer.normalize(original, Normalizer.Form.NFD)).find();
        String input = hasAccents ? original : normalized;
        if ((hasAccents ? NO_QUIET_ORIGINAL : NO_QUIET_ASCII).matcher(input).find()) return Preference.OFF;
        if ((hasAccents ? QUIET_ORIGINAL : QUIET_ASCII).matcher(input).find()) return Preference.HARD;
        return (hasAccents ? OFFICE_ORIGINAL : OFFICE_ASCII).matcher(input).find()
            ? Preference.SOFT : Preference.NONE;
    }

    private static Pattern phrase(String phrase) {
        return Pattern.compile("(?U)\\b(?:" + phrase + ")\\b");
    }

    enum Preference { NONE, SOFT, HARD, OFF }

    enum Noise { QUIET, MEDIUM, UNKNOWN, LOUD }
}
