package vn.edu.iuh.keymech.ai;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.ai.document.Document;

record ChatKnowledge(String query, String title, String faq, String subject) {
    private static final Pattern TYPING = Pattern.compile("\\b(?:tieng viet|telex|vni)\\b");
    private static final Pattern LAYOUT = Pattern.compile("(?<!\\w)(?:full[- ]?size|100%|96%|tkl|80%|75%|65%|60%|40%)(?!\\w)");
    private static final Pattern LAYOUT_QUESTION = Pattern.compile(
        "\\b(?:la gi|la sao|layout|khac|so sanh|phan biet|cum phim so|phim mui ten|hang chuc nang)\\b");
    private static final Pattern OTHER_TASK = Pattern.compile(
        "\\b(?:ve sinh|bao duong|keycap|switch|pcb|stabilizer|ket noi|firmware|bluetooth|sua|go em)\\b");
    private static final Pattern COMPARISON = Pattern.compile("\\b(?:so sanh|khac|phan biet|hay|voi|vs)\\b");
    private static final Pattern CONCEPT = Pattern.compile(
        "\\b(?:full[- ]?size|tkl|ansi|iso|linear|tactile|clicky|silent|co day|khong day|bluetooth"
            + "|hot[ -]?swap|mach han|telex|vni)\\b|(?<!\\w)(?:100|96|80|75|65|60|40)%(?!\\w)");
    private static final Pattern HOW_TO = Pattern.compile("\\b(?:cach|lam sao|huong dan|the nao)\\b");
    private static final Map<String, String> LAYOUT_FAQ = Map.of(
        "Fullsize", "Fullsize (100%) có cụm phím số riêng.",
        "96%", "Layout 96% giữ cụm phím số nhưng nén các cụm phím để tiết kiệm chỗ.",
        "TKL", "TKL (khoảng 80%) bỏ cụm phím số và giữ hàng phím chức năng cùng cụm điều hướng riêng.",
        "75%", "Layout 75% thường giữ hàng phím chức năng và phím mũi tên, bố trí gọn hơn TKL và thường không có cụm phím số riêng.",
        "65%", "Layout 65% thường giữ phím mũi tên và bỏ hàng phím chức năng riêng.",
        "60%", "Layout 60% thường dùng tổ hợp phím Fn cho các chức năng không có phím riêng.",
        "40%", "Layout 40% rất gọn và dựa nhiều vào các lớp phím.");

    static boolean isConceptComparison(String text) {
        return COMPARISON.matcher(text).find() && CONCEPT.matcher(text).results().map(match -> match.group())
            .distinct().limit(2).count() == 2;
    }

    static ChatKnowledge from(String text) {
        if (TYPING.matcher(text).find() && !OTHER_TASK.matcher(text).find()) {
            return new ChatKnowledge("Cách gõ tiếng Việt trên bàn phím cơ bằng Telex hoặc VNI", "Gõ tiếng Việt trên bàn phím cơ",
                "Bật bộ gõ tiếng Việt trên máy tính, chọn kiểu gõ Telex hoặc VNI rồi gõ như bình thường. "
                    + "Ví dụ gõ aa trong Telex hoặc a6 trong VNI để được â. Bàn phím cơ ANSI hay ISO đều dùng được.",
                "gõ tiếng Việt");
        }
        var layouts = LAYOUT.matcher(text).results()
            .map(match -> RuleBasedChatbotService.layout(match.group())).distinct().toList();
        if (!layouts.isEmpty() && LAYOUT_QUESTION.matcher(text).find() && !OTHER_TASK.matcher(text).find()) {
            String layoutQuestion = text.contains("cum phim so") ? " có cụm phím số riêng không?" : " là gì?";
            String query = layouts.size() == 1
                ? "Layout " + layouts.getFirst() + layoutQuestion
                : "Layout " + String.join(" và ", layouts) + " khác nhau thế nào?";
            String faq = String.join(" ", layouts.stream().map(LAYOUT_FAQ::get).toList());
            return new ChatKnowledge(query, "Layout bàn phím", faq, "layout " + String.join(" và ", layouts));
        }
        String subject = ChatQueryText.catalogQuery(text, Set.of());
        if (subject.isBlank()) return new ChatKnowledge("", null, null, "");
        if (COMPARISON.matcher(text).find()) {
            return new ChatKnowledge("Các loại " + subject + " khác nhau thế nào?", null, null, subject);
        }
        if (text.contains("tai sao") || text.contains("vi sao")) {
            return new ChatKnowledge("Vì sao " + subject + " quan trọng?", null, null, subject);
        }
        if (HOW_TO.matcher(text).find()) {
            return new ChatKnowledge("Cách sử dụng " + subject + " như thế nào?", null, null, subject);
        }
        return new ChatKnowledge("Giải thích " + subject + " là gì?", null, null, subject);
    }

    static String layoutFacts(String first, String second) {
        String left = RuleBasedChatbotService.layout(RuleBasedChatbotService.normalize(first));
        String right = RuleBasedChatbotService.layout(RuleBasedChatbotService.normalize(second));
        if (left == null || right == null || left.equals(right)) return "";
        return "\nNếu mẫu cần xác minh có layout " + right + " như bạn nêu: "
            + LAYOUT_FAQ.get(left) + " " + LAYOUT_FAQ.get(right);
    }

    List<Document> relevant(List<Document> documents) {
        if (title == null) return documents;
        return documents.stream().filter(document -> document.getText().lines().findFirst()
            .filter(("## " + title)::equals).isPresent()).toList();
    }
}
