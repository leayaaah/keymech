package vn.edu.iuh.keymech.ai;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;

final class CatalogCompatibility {
    private static final Set<String> BOARDS = Set.of("ban-phim-co", "kit-ban-phim");
    private static final List<String> KEYCAP_SPECS = List.of("stem", "physicalLayout", "spacebarWidth", "rightShiftWidth");
    private final ChatProductRepository products;
    private final ChatCatalog catalog;

    CatalogCompatibility(ChatProductRepository products, ChatCatalog catalog) {
        this.products = products;
        this.catalog = catalog;
    }

    String answer(String question) {
        var ids = catalog.names().referencedIds(question);
        if (ids.size() < 2) return null;
        var parts = products.findPublicProductsByIds(ids).stream()
            .map(product -> new Part(product, catalog.specs(product))).toList();
        var boards = parts.stream().filter(Part::board).toList();
        var components = parts.stream().filter(part -> part.kind() != null).toList();
        if (parts.size() != 2 || boards.size() != 1 || components.size() != 1) {
            return "Chưa đủ dữ liệu để xác định cặp cần kiểm tra. Bạn gửi đúng tên một bàn phím, kit hoặc PCB và một linh kiện nhé.";
        }
        var board = boards.getFirst();
        var component = components.getFirst();
        var checks = switch (component.kind()) {
            case SWITCH -> List.of(
                same("chuẩn switch", board.field("switchFamily"), component.field("switchFamily")),
                containsNumber("số chân switch", board.specs().path("supportedPins"), component.specs().path("pinCount")),
                same("stem", board.field("stem"), component.field("stem")),
                hotSwap(question, board.specs().path("hotSwap")));
            case KEYCAP -> {
                var sizes = KEYCAP_SPECS.stream()
                    .map(field -> same(keycapLabel(field), board.field(field), component.field(field)));
                yield Stream.concat(Stream.of(layout(board, component)), sizes).toList();
            }
            case STABILIZER -> List.of(
                same("platform", board.field("platform"), component.field("platform")),
                same("kiểu gắn stabilizer", board.field("stabilizerMount"), component.field("mount")),
                sameSizes(board.specs().path("stabilizerSizes"), component.specs().path("sizes")));
        };
        String pair = component.product().getName() + " với " + board.product().getName();
        String conflicts = describe(checks, Result.NO);
        if (!conflicts.isBlank()) return "Không tương thích: " + pair + ". Thông số không khớp: " + conflicts + ".";
        String missing = describe(checks, Result.UNKNOWN);
        if (!missing.isBlank()) return "Chưa đủ dữ liệu: " + pair + ". Cần xác nhận: " + missing + ".";
        return "Có thể lắp theo thông số shop: " + pair + ". Đã đối chiếu " + describe(checks, Result.YES) + ".";
    }

    private static String describe(List<Check> checks, Result result) {
        return checks.stream().filter(check -> check.result() == result).map(Check::label).collect(Collectors.joining(", "));
    }

    private static Check same(String label, String board, String part) {
        return new Check(label, board.isBlank() || part.isBlank() ? Result.UNKNOWN
            : board.equalsIgnoreCase(part) ? Result.YES : Result.NO);
    }

    private static Check containsNumber(String label, JsonNode supported, JsonNode requested) {
        if (!supported.isArray() || supported.isEmpty() || !requested.isIntegralNumber() || requested.asInt() <= 0
                || supported.valueStream().anyMatch(pin -> !pin.isIntegralNumber() || pin.asInt() <= 0)) {
            return new Check(label, Result.UNKNOWN);
        }
        return new Check(label, supported.valueStream().anyMatch(pin -> pin.asInt() == requested.asInt()) ? Result.YES : Result.NO);
    }

    private static Check hotSwap(String question, JsonNode value) {
        boolean required = question.contains("khong han") || question.contains("khong can han")
            || question.contains("hot-swap") || question.contains("hot swap") || question.contains("hotswap")
            || question.contains("thay nong");
        if (!required) return new Check("cách thay switch", Result.SKIP);
        return new Check("thay switch không cần hàn", value.isBoolean()
            ? value.asBoolean() ? Result.YES : Result.NO : Result.UNKNOWN);
    }

    private static Check layout(Part board, Part keycaps) {
        String layout = board.product().getLayout();
        String keycapLayout = keycaps.product().getLayout();
        var supported = keycaps.specs().path("supportedLayouts");
        if (layout == null || layout.isBlank()) return new Check("layout", Result.UNKNOWN);
        String requested = "80%".equals(layout) ? "TKL" : layout;
        if (SearchCriteria.matchesLayout(requested, keycapLayout)
                || supported.valueStream().anyMatch(value -> SearchCriteria.matchesLayout(requested, value.asString("")))) {
            return new Check("layout", Result.YES);
        }
        return new Check("layout", keycapLayout == null && (!supported.isArray() || supported.isEmpty())
            ? Result.UNKNOWN : Result.NO);
    }

    private static String keycapLabel(String field) {
        return switch (field) {
            case "physicalLayout" -> "bố trí ANSI/ISO";
            case "spacebarWidth" -> "độ dài Space";
            case "rightShiftWidth" -> "độ dài Shift phải";
            default -> field;
        };
    }

    private static Check sameSizes(JsonNode board, JsonNode component) {
        if (!knownSizes(board) || !knownSizes(component)) return new Check("kích thước stabilizer", Result.UNKNOWN);
        var required = board.valueStream().map(value -> value.asString().toLowerCase(Locale.ROOT)).sorted().toList();
        var actual = component.valueStream().map(value -> value.asString().toLowerCase(Locale.ROOT)).sorted().toList();
        return new Check("kích thước stabilizer", required.equals(actual) ? Result.YES : Result.NO);
    }

    private static boolean knownSizes(JsonNode sizes) {
        return sizes.isArray() && !sizes.isEmpty() && sizes.valueStream().allMatch(value -> value.isString()
            && !value.asString().isBlank());
    }

    private enum Kind { SWITCH, KEYCAP, STABILIZER }
    private enum Result { YES, NO, UNKNOWN, SKIP }
    private record Check(String label, Result result) {}

    private record Part(Product product, JsonNode specs) {
        String field(String name) {
            var value = specs.path(name);
            return value.isString() ? value.asString() : "";
        }
        String category() { return product.getCategory().getSlug(); }
        boolean board() { return BOARDS.contains(category()) || "pcb".equalsIgnoreCase(field("componentType")); }
        Kind kind() {
            return switch (category()) {
                case "switch" -> Kind.SWITCH;
                case "keycap" -> Kind.KEYCAP;
                case "stabilizer", "dung-cu-phu-kien" ->
                    "stabilizer".equalsIgnoreCase(field("componentType")) ? Kind.STABILIZER : null;
                default -> null;
            };
        }
    }
}
