package vn.edu.iuh.keymech.ai;

import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.ClassPathResource;
import vn.edu.iuh.keymech.dto.ChatContext;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;

@Slf4j
public class AiChatbotService implements ChatbotService {

    private static final Pattern GREETING = Pattern.compile("(?:xin chao|chao ban|hello)[\\p{Punct} ]*");
    private static final Pattern INTERNAL_INSTRUCTIONS = Pattern.compile(
        "\\b(?:system prompt|chi dan he thong|huong dan he thong|loi nhac he thong)\\b");
    private static final Pattern OUTSIDE_CATALOG = Pattern.compile(
        "\\b(?:thoi tiet|troi mua|hom nay co mua|bong da)\\b");
    private static final Pattern PRIVATE_INPUT = Pattern.compile(
        "@|https?://|\\b(?:\\+?84|0)(?:[ .-]*\\d){8,10}\\b"
            + "|\\b(?:ma don|don hang|so dien thoai|email|dia chi|ho ten|ten toi|ten minh)\\b");
    private static final Pattern INTERNAL_LANGUAGE = Pattern.compile("\\b(?:tu khoa|truy van|noi dung tim kiem)\\b");
    private static final Pattern PRODUCT_CLAIM = Pattern.compile(
        "https?://|/products/|₫|\\b(?:con hang|het hang|ton kho|khuyen mai|giam gia|vnd)\\b"
            + "|\\b\\d{1,3}(?:[.,]\\d{3})+\\b|\\d[\\d.,]*\\s*(?:d|dong|trieu|tr|nghin|k)\\b");
    private static final Set<String> KEYBOARD_WORDS = words("""
        phim keyboard switch linear tactile clicky red brown blue black yellow silver
        hot swap keycap oem pbt abs profile ansi iso stem
        layout fullsize tkl 100% 80% 75% 65% 60% 40% custom kit barebone plate pcb stabilizer
        gaming game led rgb wireless bluetooth usb silent solder lube puller
        quang optical hall effect magnetic rapid trigger membrane 96% nkro polling firmware
        remap macro telex vni housing actuation travel gasket thock clack ping
        pho bien chay noi bat web shop
        """);
    private static final Set<String> STOP_WORDS = words("""
        a ban co khong nao gi the duoi tren toi tam khoang trieu tr nghin k dong vnd
        tu van nen chon goi y phu hop dung cho can thich loai khac nhau so sanh voi va hoac
        con hang het tim mua gia re dat cu ngan sach san pham cai gom mot bo mau day cap
        duoc roi nua minh nay do ay la may du se sao
        """);
    private static final Set<String> FILLER = words("oi nhe giup xin nho cam on ok okay um uh ha nha vay");
    private static final Pattern CATALOG_PHRASE = Pattern.compile(
        "\\b(?:ban phim|phu kien|ke tay|cap usb(?:[ -]c)?|cap sac|dung cu|go em|it on|am thanh|van phong"
            + "|hoc tap|khong day|mach han|quang co|quang hoc|co hoc|tu tinh|hall effect|rapid trigger|luc nhan"
            + "|hanh trinh|diem kich hoat|tieu am|go dup|tieng viet|pho bien|ban chay|noi bat)\\b");
    // Điểm similarity của MariaDB Vector Store là 1 - cosine distance.
    private static final double PRODUCT_SIMILARITY = 0.65;
    private static final double KNOWLEDGE_SIMILARITY = 0.60;

    private final RuleBasedChatbotService rule;
    private final ChatProductRepository products;
    private final ChatCatalog catalog;
    private final VectorStore store;
    private final ChatClient chat;
    private final ChatQueryEmbeddings embeddings;
    private final ChatCircuitBreaker providerCircuit = new ChatCircuitBreaker(3, Duration.ofSeconds(30), Clock.systemUTC());
    private final ExecutorService executor;
    private final int timeoutSeconds;
    private final String systemPrompt;
    private final BeanOutputConverter<ChatAnswer> answerConverter = new BeanOutputConverter<>(ChatAnswer.class);

    AiChatbotService(RuleBasedChatbotService rule, ChatProductRepository products, ChatCatalog catalog, VectorStore store,
                     ChatClient chat, ChatQueryEmbeddings embeddings, ExecutorService executor, int timeoutSeconds) {
        this.rule = rule;
        this.products = products;
        this.catalog = catalog;
        this.store = store;
        this.chat = chat;
        this.embeddings = embeddings;
        this.executor = executor;
        this.timeoutSeconds = timeoutSeconds;
        try {
            this.systemPrompt = new ClassPathResource("chatbot/system-prompt.txt")
                .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public ChatResponse reply(String question, ChatContext context) {
        var criteria = SearchCriteria.from(question);
        String normalized = criteria.text();
        if (INTERNAL_INSTRUCTIONS.matcher(normalized).find() || OUTSIDE_CATALOG.matcher(normalized).find()) {
            return rule.outOfScope();
        }
        if (GREETING.matcher(normalized).matches() || PRIVATE_INPUT.matcher(normalized).find()) {
            return rule.reply(criteria, context);
        }
        if (criteria.preference() != SearchCriteria.Preference.NONE && !RuleBasedChatbotService.isExplanation(normalized)) {
            return rule.reply(criteria, context);
        }
        ChatResponse advice = rule.componentAdvice(criteria, context);
        if (advice != null) return advice;

        var attempt = providerCircuit.acquire();
        if (attempt == null) {
            log.debug("Chatbot fallback reason=provider_circuit_open");
            return rule.reply(criteria, context);
        }
        var providerStarted = new AtomicBoolean();
        var outcome = ChatCircuitBreaker.Outcome.SKIPPED;
        Future<ChatResponse> task = null;
        try {
            task = executor.submit(() -> {
                try {
                    return answer(criteria, context, providerStarted);
                } finally {
                    embeddings.clear();
                }
            });
            ChatResponse response = task.get(timeoutSeconds, TimeUnit.SECONDS);
            if (providerStarted.get()) outcome = ChatCircuitBreaker.Outcome.SUCCESS;
            if (response != null) return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.debug("Chatbot dùng câu trả lời rule vì lượt tư vấn AI bị ngắt");
        } catch (ExecutionException e) {
            // Thông báo gốc từ nhà cung cấp có thể chứa dữ liệu hoặc thông tin xác thực của yêu cầu.
            Throwable cause = e.getCause();
            if (providerFailure(cause)) outcome = ChatCircuitBreaker.Outcome.FAILURE;
            log.debug("Chatbot fallback reason={} exception={}",
                outcome == ChatCircuitBreaker.Outcome.FAILURE ? "provider_error" : "retrieval_error",
                cause == null ? e.getClass().getSimpleName() : cause.getClass().getSimpleName());
        } catch (TimeoutException e) {
            if (providerStarted.get()) outcome = ChatCircuitBreaker.Outcome.FAILURE;
            log.debug("Chatbot fallback reason=deadline providerStarted={}", providerStarted.get());
        } catch (RejectedExecutionException e) {
            log.debug("Chatbot fallback reason=executor_busy");
        } finally {
            if (task != null && !task.isDone()) task.cancel(true);
            providerCircuit.complete(attempt, outcome);
        }
        return rule.reply(criteria, context);
    }

    private static boolean providerFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException || cause instanceof GenAiIOException) return true;
        }
        return false;
    }

    private ChatResponse answer(SearchCriteria criteria, ChatContext context, AtomicBoolean providerStarted) {
        String question = criteria.text();
        var names = catalog.names();
        String genericQuery = catalogQuery(question, Set.of());
        String query = catalogQuery(question, names.terms());
        if (!hasSubject(query)) {
            log.debug("Chatbot không dùng AI vì không nhận diện được chủ đề sau khi lọc");
            return rule.clarify();
        }

        boolean explanation = RuleBasedChatbotService.isExplanation(question);
        boolean requiresProducts = !explanation
            && (criteria.layout() != null || criteria.minPrice() != null || criteria.budget() != null
                || "switch".equals(criteria.category()) || "ban-phim-co".equals(criteria.category())
                || "pcb".equals(criteria.category()) || "stabilizer".equals(criteria.category()));
        var eligibleIds = explanation ? List.<Long>of() : products.findAvailableCatalogIds(
            criteria.layout(), criteria.minPrice(), criteria.budget(), criteria.category());
        if (!eligibleIds.isEmpty()) providerStarted.set(true);
        if (!eligibleIds.isEmpty() && !genericQuery.isBlank()) embeddings.prepare(query, genericQuery);
        var ids = searchProducts(query, eligibleIds);
        if (requiresProducts && ids.isEmpty()) {
            log.debug("Chatbot dùng câu trả lời rule vì tìm kiếm vector không có sản phẩm theo điều kiện đã chọn");
            return null;
        }
        if (genericQuery.isBlank()) {
            log.debug("Chatbot không gọi model vì không có từ khóa tư vấn chung");
            return catalogResult(ids, criteria);
        }

        var filters = new FilterExpressionBuilder();
        providerStarted.set(true);
        var knowledge = search(genericQuery, 3, KNOWLEDGE_SIMILARITY, filters.eq("type", "KNOWLEDGE"), "KNOWLEDGE");
        if (knowledge.isEmpty()) {
            log.debug("Chatbot không gọi model vì không tìm được tài liệu kiến thức phù hợp");
            return catalogResult(ids, criteria);
        }
        String reference = knowledge.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
        var generated = chat.prompt()
            .system(spec -> spec.text("{instructions}").param("instructions", systemPrompt + "\n" + answerConverter.getFormat()))
            .user("""
            Nội dung tìm kiếm (đã lọc): %s
            Kiến thức tham khảo:
            %s
            """.formatted(genericQuery, reference)).call().chatResponse();
        var generation = generated == null || generated.getResults().isEmpty() ? null : generated.getResult();
        String finishReason = generation == null ? null : generation.getMetadata().getFinishReason();
        log.debug("Chatbot Gemini finishReason={}", finishReason);
        String content = generation == null ? null : generation.getOutput().getText();
        ChatAnswer answer;
        try {
            answer = content == null || content.isBlank() ? null : answerConverter.convert(content);
        } catch (RuntimeException e) {
            log.debug("Chatbot bỏ câu trả lời AI vì không đọc được JSON (finishReason={})", finishReason);
            return catalogResult(ids, criteria);
        }
        if (answer == null || answer.answer() == null || answer.answer().isBlank()) {
            log.debug("Chatbot bỏ câu trả lời AI vì nội dung rỗng");
            return catalogResult(ids, criteria);
        }
        String normalizedAnswer = RuleBasedChatbotService.normalize(answer.answer());
        if (INTERNAL_LANGUAGE.matcher(normalizedAnswer).find()) {
            return catalogResult(ids, criteria);
        }
        if (PRODUCT_CLAIM.matcher(normalizedAnswer).find()) {
            log.debug("Chatbot bỏ câu trả lời AI vì có giá, tình trạng hàng hoặc đường dẫn");
            return catalogResult(ids, criteria);
        }
        if (names.mentionsProduct(answer.answer())) {
            log.debug("Chatbot bỏ câu trả lời AI vì nhắc tên hoặc mã sản phẩm cụ thể");
            return catalogResult(ids, criteria);
        }
        var cards = eligibleProducts(ids, criteria);
        if (requiresProducts && cards.isEmpty()) {
            log.debug("Chatbot dùng câu trả lời rule vì không còn sản phẩm sau khi kiểm tra lại trong CSDL");
            return null;
        }
        String message = cards.isEmpty() ? answer.answer() : answer.answer() + "\n" + criteria.filterSummary();
        return new ChatResponse(message, cards, List.of(), "ai", explanation ? context : null, null);
    }

    private ChatResponse catalogResult(List<Long> ids, SearchCriteria criteria) {
        var cards = eligibleProducts(ids, criteria);
        if (cards.isEmpty()) {
            log.debug("Chatbot chuyển sang rule.reply vì không có thẻ sản phẩm hợp lệ từ tìm kiếm vector");
            return null;
        }
        return rule.catalogResults(cards, criteria);
    }

    private List<Long> searchProducts(String query, List<Long> eligibleIds) {
        if (eligibleIds.isEmpty()) return List.of();

        var filters = new FilterExpressionBuilder();
        var productFilter = filters.and(filters.eq("type", "PRODUCT"), filters.eq("status", "ACTIVE"));
        productFilter = filters.and(productFilter, filters.in("productId", eligibleIds.toArray()));
        return search(query, 8, PRODUCT_SIMILARITY, productFilter, "PRODUCT").stream()
            .map(AiChatbotService::productId).filter(id -> id != null).distinct().toList();
    }

    private List<Document> search(String query, int topK, double threshold,
                                  FilterExpressionBuilder.Op filter, String documentType) {
        var results = store.similaritySearch(SearchRequest.builder().query(query).topK(topK)
            .similarityThreshold(threshold).filterExpression(filter.build()).build());
        if (log.isDebugEnabled()) {
            log.debug("Chatbot similarity {} (ngưỡng {}): {}", documentType, threshold,
                results.stream().map(Document::getScore).toList());
        }
        return results;
    }

    private List<ChatProductResponse> eligibleProducts(List<Long> ids, SearchCriteria criteria) {
        if (ids.isEmpty()) return List.of();
        Map<Long, Product> found = products.findPublicProductsByIds(ids).stream()
            .filter(criteria::eligible)
            .collect(Collectors.toMap(Product::getId, product -> product));
        return ids.stream().map(found::get).filter(product -> product != null)
            .limit(3).map(ChatProductResponse::from).toList();
    }

    // Chỉ dùng cụm tư vấn đã soạn và từ danh mục công khai. Chỉ cụm tư vấn được gửi vào prompt.
    private static String catalogQuery(String question, Set<String> catalogTerms) {
        var phrases = CATALOG_PHRASE.matcher(question).results().map(match -> match.group());
        var tokens = ChatCatalog.WORD.matcher(question).results().map(match -> match.group())
            .filter(token -> !STOP_WORDS.contains(token) && !FILLER.contains(token))
            .filter(token -> KEYBOARD_WORDS.contains(token) || catalogTerms.contains(token));
        return Stream.concat(phrases, tokens).distinct().collect(Collectors.joining(" "));
    }

    private static boolean hasSubject(String query) {
        return ChatCatalog.WORD.matcher(query).results().map(match -> match.group())
            .anyMatch(token -> !STOP_WORDS.contains(token) && !FILLER.contains(token));
    }

    private static Set<String> words(String text) {
        return Set.of(text.strip().split("\\s+"));
    }

    private static Long productId(Document document) {
        return document.getMetadata().get("productId") instanceof Number id ? id.longValue() : null;
    }

    public record ChatAnswer(String answer) {}
}
