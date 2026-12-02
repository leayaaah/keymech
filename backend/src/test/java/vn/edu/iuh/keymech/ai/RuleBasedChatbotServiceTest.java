package vn.edu.iuh.keymech.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import tools.jackson.databind.ObjectMapper;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.model.Category;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.service.RecommendationService;

class RuleBasedChatbotServiceTest {

    private final ChatProductRepository products = mock(ChatProductRepository.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final ChatCatalog catalog = new ChatCatalog(products, mapper);
    private final RuleBasedChatbotService chatbot = new RuleBasedChatbotService(products, mapper, catalog);

    @Test
    @DisplayName("TC-BOT-08: phím 75% dưới 2 triệu chỉ lấy sản phẩm phù hợp từ CSDL")
    void reply_layoutAndBudget_queriesActiveProducts() {
        Product product = new Product();
        product.setId(5L);
        product.setName("Bàn phím 75%");
        product.setPrice(BigDecimal.valueOf(1_800_000));
        product.setStockQuantity(2);
        when(products.recommend(eq("75%"), eq(null), eq(BigDecimal.valueOf(2_000_000)), eq(null), eq("ban-phim-co"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(product)));

        var response = chatbot.reply("Phím 75% dưới 2 triệu");

        verify(products).recommend(eq("75%"), eq(null), eq(BigDecimal.valueOf(2_000_000)), eq(null), eq("ban-phim-co"), any(Pageable.class));
        assertEquals("rule", response.mode());
        assertEquals(1, response.products().size());
        assertEquals(BigDecimal.valueOf(1_800_000), response.products().getFirst().price());
        assertEquals("/products/5", response.products().getFirst().url());
    }

    @ParameterizedTest
    @CsvSource({
        "bàn phím cơ phổ biến trên web,,",
        "bán chạy nhất,,",
        "hot nhất shop,,",
        "75% phổ biến dưới 2 triệu,75%,2000000"
    })
    void reply_popularKeyboardUsesStoreCatalogInBothModes(String question, String layout, BigDecimal budget) {
        var product = new Product();
        product.setId(5L);
        product.setName("Bàn phím 75%");
        product.setPrice(BigDecimal.valueOf(1_800_000));
        product.setStockQuantity(2);
        var ranked = mock(ChatProductRepository.PopularProduct.class);
        when(ranked.getProduct()).thenReturn(product);
        when(products.findPopular(eq(layout), eq(null), eq(budget), eq(null), any(Pageable.class)))
            .thenReturn(List.of(ranked));

        var executor = mock(ExecutorService.class);
        var ai = new AiChatbotService(chatbot, products, catalog, null, null, null, executor, 8, mock(RecommendationService.class));
        var response = chatbot.reply(question);

        assertEquals("recommend", response.intent());
        assertTrue(response.answer().contains("chưa có số liệu bán"));
        assertTrue(response.answer().contains("ngân sách khoảng bao nhiêu?"));
        assertFalse(response.answer().contains("phổ biến"));
        assertFalse(response.answer().contains("từ khóa"));
        assertEquals(List.of(ChatProductResponse.from(product)), response.products());
        assertEquals(response, ai.reply(question));
        verifyNoInteractions(executor);
    }

    @Test
    void reply_popularKeyboardUsesSalesLabelOnlyForSoldCards() {
        var soldProduct = new Product();
        soldProduct.setId(1L);
        soldProduct.setStockQuantity(2);
        var sold = mock(ChatProductRepository.PopularProduct.class);
        when(sold.getProduct()).thenReturn(soldProduct);
        when(sold.getUnitsSold()).thenReturn(4L);
        var unsold = mock(ChatProductRepository.PopularProduct.class);
        when(products.findPopular(eq(null), eq(null), eq(null), eq(null), any(Pageable.class)))
            .thenReturn(List.of(sold, unsold));

        var response = chatbot.reply("bán chạy nhất");

        assertTrue(response.answer().contains("phổ biến trên KeyMech"));
        assertEquals(List.of(ChatProductResponse.from(soldProduct)), response.products());
    }

    @Test
    void reply_popularKeyboardWithNoMatchesAvoidsInternalTerms() {
        var response = chatbot.reply("75% phổ biến dưới 2 triệu");

        assertEquals("noResults", response.intent());
        assertTrue(response.products().isEmpty());
        assertFalse(response.answer().contains("từ khóa"));
        assertFalse(response.answer().contains("truy vấn"));
    }

    @Test
    void reply_shortKeyboardQuestionOffersProductsAndOneFollowUpInBothModes() {
        var product = new Product();
        product.setId(5L);
        product.setName("Bàn phím 75%");
        product.setPrice(BigDecimal.valueOf(1_800_000));
        product.setStockQuantity(2);
        when(products.recommend(eq(null), eq(null), eq(null), eq(null), eq("ban-phim-co"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(product)));
        var executor = mock(ExecutorService.class);
        var ai = new AiChatbotService(chatbot, products, catalog, null, null, null, executor, 8, mock(RecommendationService.class));

        var response = chatbot.reply("bàn phím cơ");

        assertEquals("recommend", response.intent());
        assertEquals(List.of(ChatProductResponse.from(product)), response.products());
        assertTrue(response.answer().contains("ngân sách khoảng bao nhiêu?"));
        assertEquals(response, ai.reply("bàn phím cơ"));
        verifyNoInteractions(executor);
    }

    @Test
    @DisplayName("TC-BOT-15: câu hỏi ngoài phạm vi không truy vấn sản phẩm")
    void reply_weatherQuestion_returnsOutOfScope() {
        var response = chatbot.reply("Hôm nay có mưa không?");
        assertTrue(response.answer().contains("chỉ tư vấn bàn phím"));
        verify(products, never()).recommend(any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @DisplayName("FAQ linh kiện trả lời ở cả hai chế độ mà không gọi Gemini")
    @CsvSource({
        "Mạch hàn là sao?, tháo mối hàn cũ",
        "Mach han co thay switch duoc khong?, tháo mối hàn cũ",
        "Hot-swap là gì?, socket",
        "Switch 3/5 chân khác nhau thế nào?, hai lỗ tương ứng",
        "Red switch khác blue switch chỗ nào, Blue thường là clicky",
        "Red switch khác Blue switch?, Red thường là linear",
        "Linear với tactile khác nhau sao, Brown thường là tactile",
        "So sánh switch Red và Blue, Red thường êm hơn Blue",
        "Switch quang cơ và cơ học khác chỗ nào, cảm biến ánh sáng",
        "Quang cơ khác cơ học?, tiếp điểm kim loại",
        "Optical hoạt động thế nào?, PCB hỗ trợ đúng chuẩn",
        "Keycap là gì?, stem",
        "Switch này lắp được vào bàn phím của mình không?, model và phiên bản bàn phím hoặc PCB",
        "Bộ keycap này có vừa layout 75% không?, kiểu stem của switch và bố trí phím thực tế",
        "Làm sao kiểm tra tương thích linh kiện Custom?, Bạn muốn kiểm tra switch hay keycap?"
    })
    void reply_componentFaq_matchesInBothModes(String question, String expected) {
        var executor = mock(ExecutorService.class);
        var ai = new AiChatbotService(chatbot, products, catalog, null, null, null, executor, 8, mock(RecommendationService.class));

        var ruleResponse = chatbot.reply(question);
        assertTrue(ruleResponse.answer().contains(expected), ruleResponse.answer());
        assertEquals("rule", ruleResponse.mode());
        assertTrue(ruleResponse.products().isEmpty());
        assertEquals(ruleResponse, ai.reply(question));
        verify(products, never()).findPublicProductsByIds(any());
        verify(products, never()).recommend(any(), any(), any(), any(), any(), any());
        verifyNoInteractions(executor);
    }

    @Test
    void reply_unrecognizedExplanation_asksForDetailsWithoutCatalogSearch() {
        var response = chatbot.reply("Firmware remap là gì?");

        assertEquals("clarify", response.intent());
        assertTrue(response.products().isEmpty());
        verifyNoInteractions(products);
    }

    @ParameterizedTest
    @CsvSource({
        "Phím 75% là gì?,phím mũi tên",
        "75% khác TKL thế nào?,cụm điều hướng riêng",
        "Gõ tiếng Việt trên phím cơ thế nào?,Telex hoặc VNI"
    })
    @DisplayName("TC-BOT-19: Câu kiến thức giữ đúng chủ đề khi dùng Rule")
    void reply_knownKnowledge_usesTheMatchingFaq(String message, String expected) {
        var response = chatbot.reply(message);

        assertEquals("knowledge", response.intent());
        assertTrue(response.answer().contains(expected));
        assertTrue(response.products().isEmpty());
        verify(products, never()).recommend(any(), any(), any(), any(), any(), any());
        verify(products, never()).findPublicProductsByIds(any());
    }

    @ParameterizedTest
    @CsvSource({
        "MX, 5, Có thể lắp theo thông số shop",
        "Optical, 5, Không tương thích",
        "MX, 3, Không tương thích",
        "MX, 0, Chưa đủ dữ liệu"
    })
    void namedCompatibility_requiresEvidenceForEachSwitchSpec(String family, int pins, String expected) {
        var board = part(10, "kit-ban-phim", "Kit KM75 Barebone 75%", 1_000_000, 2, "75%", null,
            "{\"switchFamily\":\"MX\",\"supportedPins\":[5],\"stem\":\"MX\",\"hotSwap\":true}");
        var switches = part(11, "switch", "Cherry MX Red (gói 35)", 190_000, 4, null, "Linear",
            "{\"switchFamily\":\"" + family + "\",\"pinCount\":" + pins + ",\"stem\":\"MX\"}");
        var boardName = mock(ChatProductRepository.CatalogName.class);
        when(boardName.getId()).thenReturn(board.getId());
        when(boardName.getName()).thenReturn(board.getName());
        var switchName = mock(ChatProductRepository.CatalogName.class);
        when(switchName.getId()).thenReturn(switches.getId());
        when(switchName.getName()).thenReturn(switches.getName());
        when(products.findPublicCatalogNames()).thenReturn(List.of(boardName, switchName));
        when(products.findPublicProductsByIds(any())).thenReturn(List.of(board, switches));

        var response = chatbot.reply("Cherry MX Red lắp được vào KM75 không?");

        assertEquals("catalogCompatibility", response.intent());
        assertTrue(response.answer().startsWith(expected), response.answer());
        assertTrue(response.products().isEmpty());
        var hotSwap = chatbot.reply("Cherry MX Red với KM75 có hot-swap không?");
        assertEquals("catalogCompatibility", hotSwap.intent());
        assertTrue(hotSwap.answer().startsWith(expected), hotSwap.answer());
    }

    @Test
    @DisplayName("TC-BOT-20: Xác nhận biến thể trước khi đối chiếu tên mẫu")
    void reply_ambiguousModel_waitsForVariant() {
        var pro = part(10, "ban-phim-co", "Keychron K8 Pro TKL", 2_500_000, 0, "TKL", "Tactile",
            "{\"connectivity\":\"USB-C và Bluetooth\"}");
        var standard = part(11, "ban-phim-co", "Keychron K8 TKL", 2_390_000, 3, "TKL", "Tactile", "{}");
        var compact = part(12, "ban-phim-co", "Keychron K6 65%", 1_990_000, 5, "65%", "Linear", "{}");
        var models = List.of(pro, standard, compact);
        var names = models.stream().map(product -> {
            var item = mock(ChatProductRepository.CatalogName.class);
            when(item.getName()).thenReturn(product.getName());
            when(item.getId()).thenReturn(product.getId());
            return item;
        }).toList();
        when(products.findPublicCatalogNames()).thenReturn(names);
        when(products.findPublicProductsByIds(any())).thenAnswer(call -> {
            java.util.Collection<Long> ids = call.getArgument(0);
            return models.stream().filter(product -> ids.contains(product.getId())).toList();
        });

        var ambiguity = chatbot.reply("K6 với K8 khác gì?");
        assertTrue(ambiguity.answer().contains("khớp nhiều mẫu"));
        assertTrue(ambiguity.products().isEmpty());
        assertEquals(12L, ambiguity.context().comparisonProductId());

        var resolved = chatbot.reply("K8 Pro", ambiguity.context());
        assertEquals("compare", resolved.intent());
        assertEquals(List.of(12L, 10L), resolved.products().stream().map(ChatProductResponse::id).toList());
        assertFalse(resolved.products().getLast().inStock());
        assertTrue(resolved.answer().contains("USB-C và Bluetooth"));
        assertTrue(resolved.answer().contains("Hết hàng"));
    }

    @Test
    void requestedSwitchType_preservesPositiveFiltersWithNoisePreferences() {
        assertEquals("linear", SearchCriteria.from("Switch linear không ồn").requestedSwitchType());
        assertNull(SearchCriteria.from("Switch không muốn clicky").requestedSwitchType());
    }

    @Test
    void reply_linearSwitchPurchase_returnsCatalogCards() {
        Product product = part(6, "switch", "Switch Linear", 120_000, 10, null, "Linear", "{}");
        when(products.findAvailableCatalogIds(null, null, null, "switch", null, "linear"))
            .thenReturn(List.of(6L));
        when(products.findPublicProductsByIds(List.of(6L))).thenReturn(List.of(product));

        var response = chatbot.reply("Switch linear");

        assertEquals("recommend", response.intent());
        assertEquals(List.of(6L), response.products().stream().map(ChatProductResponse::id).toList());
    }

    @ParameterizedTest
    @CsvSource({
        "Switch ít ồn, 3 2",
        "Switch không ồn, 3 2",
        "Switch khong on, 3 2",
        "Switch văn phòng, 3 2 1",
        "Switch này không ổn, 1 2 3"
    })
    void reply_switchNoise_ranksInStockProductsInBothModes(String question, String expectedIds) {
        var matches = List.of(
            part(1, "switch", "Clicky", 30_000, 7, null, "Clicky", "{}"),
            part(2, "switch", "Linear", 40_000, 8, null, "Linear", "{}"),
            part(3, "switch", "Silent", 60_000, 3, null, "Linear", "{\"silent\":true}"),
            part(4, "switch", "Silent hết hàng", 10_000, 0, null, "Linear", "{\"silent\":true}"));
        when(products.recommend(eq(null), eq(null), eq(null), eq("switch"), eq("switch"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(matches));

        var response = chatbot.reply(question);
        var ids = java.util.Arrays.stream(expectedIds.split(" ")).map(Long::valueOf).toList();
        assertEquals(ids, response.products().stream().map(ChatProductResponse::id).toList());
        assertTrue(response.answer().contains("còn hàng"));
        if (ids.getFirst() == 3L) {
            var recommendations = mock(RecommendationService.class);
            var store = mock(VectorStore.class);
            var eligible = List.of(1L, 2L, 3L);
            when(products.findAvailableCatalogIds(null, null, null, "switch", null, null)).thenReturn(eligible);
            when(products.findPublicProductsByIds(eligible)).thenReturn(matches);
            // Kết quả vector không được vượt ưu tiên silent và ràng buộc còn hàng.
            when(recommendations.findChatProducts(any(), eq(eligible), eq(store))).thenReturn(eligible);
            try (var executor = Executors.newSingleThreadExecutor()) {
                var ai = new AiChatbotService(chatbot, products, catalog, store, null,
                    mock(ChatQueryEmbeddings.class), executor, 8, recommendations);
                assertEquals(response, ai.reply(question));
            }
            verify(recommendations).findChatProducts(any(), eq(eligible), eq(store));
        }
    }

    @Test
    void reply_quietWithoutConfirmedSilent_saysSoAndExcludesClicky() {
        when(products.recommend(eq(null), eq(null), eq(null), eq("switch"), eq("switch"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(
                part(1, "switch", "Clicky", 5_000, 2, null, "Clicky", "{}"),
                part(2, "switch", "Silent chưa xác nhận", 8_000, 2, null, "Tactile", "{}"))));

        var response = chatbot.reply("Switch gõ êm");

        assertEquals(List.of(2L), response.products().stream().map(ChatProductResponse::id).toList());
        assertTrue(response.answer().contains("chưa có switch silent được xác nhận còn hàng"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dung-cu-phu-kien", "stabilizer"})
    @DisplayName("Tư vấn Custom 75% dưới 2 triệu từ danh mục đang bán")
    void reply_quietCustomBuild_suggestsComponentsInBothModes(String stabilizerCategory) {
        var executor = mock(ExecutorService.class);
        var ai = new AiChatbotService(chatbot, products, catalog, null, null, null, executor, 8, mock(RecommendationService.class));
        String question = "mình muốn custom phím cơ dưới 2tr layout 75% gõ êm chút";
        String board = """
            {"keys":84,"includes":"Case, PCB, Plate","platform":"Test75","switchFamily":"MX",
             "supportedPins":[3,5],"stem":"MX","physicalLayout":"ANSI","spacebarWidth":"6.25u","rightShiftWidth":"1.75u"}
            """;
        String silent = """
            {"pack":35,"pinCount":5,"switchFamily":"MX","silent":true}
            """;
        when(products.findCustomCandidates("75%")).thenReturn(List.of(
            part(1, "kit-ban-phim", "Kit 75 mẫu", 850_000, 10, "75%", null, board),
            part(2, "dung-cu-phu-kien", "PCB rời trùng kit", 200_000, 5, "75%", null,
                "{\"componentType\":\"pcb\",\"platform\":\"Test75\"}"),
            part(3, "switch", "Silent Linear mẫu", 205_000, 3, null, "Linear", silent),
            part(4, "switch", "Silent hết hàng", 100_000, 0, null, "Linear", silent),
            part(5, "switch", "Silent thiếu gói", 105_000, 2, null, "Linear", silent),
            part(6, stabilizerCategory, "Stabilizer mẫu", 140_000, 5, "75%", null,
                "{\"componentType\":\"stabilizer\",\"platform\":\"Test75\"}"),
            part(7, "keycap", "Bộ keycap mẫu", 265_000, 5, "75%", null,
                "{\"stem\":\"MX\",\"physicalLayout\":\"ANSI\",\"spacebarWidth\":\"6.25u\",\"rightShiftWidth\":\"1.75u\"}"),
            part(8, "keycap", "Bộ keycap ISO", 180_000, 8, "75%", null, "{\"physicalLayout\":\"ISO\"}"),
            part(9, "kit-ban-phim", "Kit layout khác", 500_000, 5, "65%", null, board),
            part(10, "switch", "Silent không tương thích", 100_000, 9, null, "Linear",
                "{\"pack\":35,\"switchFamily\":\"Optical\",\"silent\":true}"),
            part(11, "switch", "Silent chưa xác nhận", 99_000, 8, null, "Linear",
                "{\"pack\":35,\"switchFamily\":\"MX\",\"pinCount\":5}")
        ));

        var response = chatbot.reply(question);

        for (String expected : List.of("layout 75%", "2.000.000 ₫", "Kit 75 mẫu", "PCB đi kèm kit",
                "Silent Linear mẫu", "Cần 3 gói", "Stabilizer mẫu", "Bộ keycap mẫu", "1.870.000 ₫")) {
            assertTrue(response.answer().contains(expected), response.answer());
        }
        assertEquals(List.of(1L, 3L, 6L, 7L), response.products().stream().map(ChatProductResponse::id).toList());
        assertEquals(List.of(1, 3, 1, 1), response.products().stream().map(ChatProductResponse::quantity).toList());
        assertEquals(response, ai.reply(question));
        verifyNoInteractions(executor);
    }

    @Test
    void reply_customBuildWhenCatalogLacksParts_reportsGaps() {
        when(products.findCustomCandidates("TKL")).thenReturn(List.of(
            part(1, "kit-ban-phim", "Kit quá ngân sách", 3_600_000, 7, "TKL", null, null),
            part(2, "switch", "Switch linear mẫu", 250_000, 7, null, "Linear", "{\"pack\":35}"),
            part(3, "keycap", "Keycap Artisan ESC", 175_000, 10, null, null, "{}")));
        var response = chatbot.reply("Gợi ý cấu hình tự lắp bàn phím TKL gõ êm dưới 2 triệu");

        assertTrue(response.answer().contains("layout TKL"));
        assertTrue(response.answer().contains("Kit quá ngân sách"));
        assertTrue(response.answer().contains("chưa xác nhận mẫu này là silent"));
        assertTrue(response.answer().contains("Chưa có bộ keycap"));
        assertTrue(response.answer().contains("vượt ít nhất"));
        assertTrue(response.products().isEmpty());
    }

    @Test
    void reply_customNamedSwitchNeverSubstitutesAnotherColor() {
        when(products.findCustomCandidates("75%")).thenReturn(List.of(
            part(1, "kit-ban-phim", "Kit 75 mẫu", 900_000, 2, "75%", null,
                "{\"keys\":84,\"includes\":\"PCB, Stabilizer\"}"),
            part(2, "switch", "Cherry MX Red", 240_000, 2, null, "Linear", "{\"pack\":35}"),
            part(3, "switch", "Gateron Yellow", 180_000, 9, null, "Linear", "{\"pack\":35,\"silent\":true}")));

        var prompt = chatbot.reply("Tư vấn Custom");
        assertEquals("custom", prompt.intent());
        assertTrue(prompt.products().isEmpty());
        var build = chatbot.reply("75%, gõ êm, switch Red", prompt.context());
        assertEquals("red", build.context().switchName());
        assertTrue(build.answer().contains("Chưa có switch RED"));
        assertTrue(build.answer().contains("Ngân sách bạn dự kiến"));
        assertEquals(List.of(1L), build.products().stream().map(ChatProductResponse::id).toList());
    }

    private static Product part(long id, String slug, String name, int price, int stock, String layout,
                                String switchType, String specs) {
        Category category = new Category();
        category.setSlug(slug);
        Product product = new Product();
        product.setId(id);
        product.setCategory(category);
        product.setName(name);
        product.setPrice(BigDecimal.valueOf(price));
        product.setStockQuantity(stock);
        product.setLayout(layout);
        product.setSwitchType(switchType);
        product.setSpecs(specs);
        return product;
    }

    @Test
    void reply_customProcessQuestion_keepsServiceAnswer() {
        var response = chatbot.reply("Custom gồm những bước nào?");

        assertTrue(response.answer().contains("gửi yêu cầu Custom"));
        verifyNoInteractions(products);
    }

    @Test
    void reply_purchaseQuestionWithPins_stillLooksUpProducts() {
        when(products.recommend(eq(null), eq(null), eq(BigDecimal.valueOf(500_000)), eq("switch"), eq("switch"), any(Pageable.class)))
            .thenReturn(Page.empty());

        chatbot.reply("Mua switch 5 chân dưới 500 nghìn");

        verify(products).recommend(eq(null), eq(null), eq(BigDecimal.valueOf(500_000)), eq("switch"), eq("switch"), any(Pageable.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Fullsize dưới 2000000", "Full-size dưới 2.000.000đ", "Full size dưới 2,000,000 VND",
        "Phím 100% dưới 2tr"
    })
    void reply_fullsizeAliasesAndBudget_useCatalogLayout(String question) {
        when(products.recommend(eq("Fullsize"), eq(null), eq(BigDecimal.valueOf(2_000_000)),
            eq(null), eq("ban-phim-co"), any(Pageable.class))).thenReturn(Page.empty());

        chatbot.reply(question);

        verify(products).recommend(eq("Fullsize"), eq(null), eq(BigDecimal.valueOf(2_000_000)),
            eq(null), eq("ban-phim-co"), any(Pageable.class));
    }

    @ParameterizedTest
    @CsvSource({
        "Phím 80% dưới 2tr5, TKL, , 2500000",
        "Phím 96% dưới 2 triệu rưỡi, 96%, , 2500000",
        "Phím 96% dưới 2 củ, 96%, , 2000000",
        "Phím 80% trên 3 triệu, TKL, 3000001, ",
        "Phím 96% từ 2 triệu, 96%, 2000000, ",
        "Phím 96% từ 2 đến 3 triệu, 96%, 2000000, 3000000"
    })
    void reply_layoutAndPriceRange_usesBothBounds(String question, String layout, BigDecimal minimum, BigDecimal maximum) {
        when(products.recommend(eq(layout), eq(minimum), eq(maximum), eq(null), eq("ban-phim-co"), any(Pageable.class)))
            .thenReturn(Page.empty());

        assertEquals("noResults", chatbot.reply(question).intent());
        verify(products).recommend(eq(layout), eq(minimum), eq(maximum), eq(null), eq("ban-phim-co"), any(Pageable.class));
    }
}
