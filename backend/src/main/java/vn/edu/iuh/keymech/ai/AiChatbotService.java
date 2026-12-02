package vn.edu.iuh.keymech.ai;

import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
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
import vn.edu.iuh.keymech.ai.RuleBasedChatbotService.ChatTurn;
import vn.edu.iuh.keymech.dto.ChatContext;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.service.RecommendationService;

@Slf4j
public class AiChatbotService implements ChatbotService {

    private static final Pattern PRIVATE_INPUT = Pattern.compile(
        "@|https?://|\\b(?:\\+?84|0)(?:[ .-]*\\d){8,10}\\b"
            + "|\\b(?:ma don|don hang|so dien thoai|email|dia chi|ho ten|ten toi|ten minh)\\b");
    private static final Pattern INTERNAL_LANGUAGE = Pattern.compile("\\b(?:tu khoa|truy van|noi dung tim kiem)\\b");
    private static final Pattern PRODUCT_CLAIM = Pattern.compile(
        "https?://|/products/|₫|\\b(?:con hang|het hang|ton kho|khuyen mai|giam gia|vnd)\\b"
            + "|\\b\\d{1,3}(?:[.,]\\d{3})+\\b|\\d[\\d.,]*\\s*(?:d|dong|trieu|tr|nghin|k)\\b");
    // Điểm similarity của MariaDB Vector Store là 1 - cosine distance.
    private static final double KNOWLEDGE_SIMILARITY = 0.60;

    private final RuleBasedChatbotService rule;
    private final ChatProductRepository products;
    private final ChatCatalog catalog;
    private final VectorStore store;
    private final ChatClient chat;
    private final ChatQueryEmbeddings embeddings;
    private final RecommendationService recommendations;
    private final ChatCircuitBreaker providerCircuit = new ChatCircuitBreaker(3, Duration.ofSeconds(30), Clock.systemUTC());
    private final ExecutorService executor;
    private final int timeoutSeconds;
    private final String systemPrompt;
    private final BeanOutputConverter<ChatAnswer> answerConverter = new BeanOutputConverter<>(ChatAnswer.class);

    AiChatbotService(RuleBasedChatbotService rule, ChatProductRepository products, ChatCatalog catalog, VectorStore store,
                     ChatClient chat, ChatQueryEmbeddings embeddings, ExecutorService executor, int timeoutSeconds,
                     RecommendationService recommendations) {
        this.rule = rule;
        this.products = products;
        this.catalog = catalog;
        this.store = store;
        this.chat = chat;
        this.embeddings = embeddings;
        this.recommendations = recommendations;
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
        var turn = rule.route(question, context);
        if (turn.direct() != null) return turn.direct();
        var comparison = turn.comparison() == null ? null : rule.comparison(turn);
        if (PRIVATE_INPUT.matcher(turn.criteria().text()).find()
                || (comparison != null && comparison.adviceFacts().isBlank() && comparison.unresolvedQuery().isBlank())
                || (turn.knowledge() != null && turn.knowledge().query().isBlank())) {
            return fallback(turn, comparison);
        }

        var attempt = providerCircuit.acquire();
        if (attempt == null) {
            log.debug("Chatbot fallback reason=provider_circuit_open");
            return fallback(turn, comparison);
        }
        var providerStarted = new AtomicBoolean();
        var outcome = ChatCircuitBreaker.Outcome.SKIPPED;
        Future<ChatResponse> task = null;
        try {
            task = executor.submit(() -> {
                try {
                    return answer(turn, comparison, providerStarted);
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
        return fallback(turn, comparison);
    }

    private ChatResponse fallback(ChatTurn turn, ChatComparison.Result comparison) {
        return comparison == null ? rule.fallback(turn) : comparison.response();
    }

    private static boolean providerFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException || cause instanceof GenAiIOException) return true;
        }
        return false;
    }

    private ChatResponse answer(ChatTurn turn, ChatComparison.Result comparison, AtomicBoolean providerStarted) {
        if (comparison != null) return compare(comparison, providerStarted);
        if (turn.knowledge() != null) {
            var question = turn.knowledge();
            var knowledge = question.relevant(searchKnowledge(question.query(), providerStarted));
            if (knowledge.isEmpty()) return null;
            String answer = generate(question.query(), reference(knowledge), "");
            return answer == null ? null : new ChatResponse(answer, List.of(), List.of(), "ai", turn.context(),
                "knowledge");
        }
        return productAnswer(turn, providerStarted);
    }

    private ChatResponse productAnswer(ChatTurn turn, AtomicBoolean providerStarted) {
        var criteria = turn.criteria();
        var names = catalog.names();
        String generic = ChatQueryText.catalogQuery(criteria.text(), Set.of());
        String productQuery = ChatQueryText.catalogQuery(criteria.text(), names.terms());
        var eligible = rule.availableIds(turn);
        if (eligible.isEmpty()) return null;
        boolean preference = criteria.preference() != SearchCriteria.Preference.NONE;
        boolean structured = turn.hasHardProductFilters() || preference;
        boolean useVector = !structured || preference || ChatQueryText.hasProductPreferences(criteria.text());
        List<Long> selected = eligible;
        if (useVector && !productQuery.isBlank()) {
            providerStarted.set(true);
            if (!preference && !generic.isBlank()) embeddings.prepare(productQuery, generic);
            var ranked = recommendations.findChatProducts(productQuery, eligible, store);
            selected = structured ? Stream.concat(ranked.stream(), eligible.stream()).distinct().toList() : ranked;
        }
        if (selected.isEmpty()) return null;

        if (preference) return rule.productsFromIds(turn, selected);
        if (generic.isBlank()) return productResult(turn, selected, structured);
        var knowledge = searchKnowledge(generic, providerStarted);
        if (knowledge.isEmpty()) return productResult(turn, selected, structured);
        String answer = generate(generic, reference(knowledge), "");
        ChatResponse catalogResult = productResult(turn, selected, structured);
        if (answer == null || catalogResult == null || catalogResult.products().isEmpty()) return catalogResult;
        return new ChatResponse(answer + "\n" + criteria.filterSummary(), catalogResult.products().stream().limit(3).toList(),
            List.of(), "ai", null, "recommend");
    }

    private ChatResponse productResult(ChatTurn turn, List<Long> ids, boolean structured) {
        if (structured) {
            var result = rule.productsFromIds(turn, ids);
            return result.products().isEmpty() ? null : result;
        }
        var cards = recommendations.visibleChatProducts(ids, turn.criteria()::eligible).stream()
            .map(ChatProductResponse::from).toList();
        return cards.isEmpty() ? null : rule.catalogResults(cards, turn.criteria());
    }

    private ChatResponse compare(ChatComparison.Result comparison, AtomicBoolean providerStarted) {
        var base = comparison.response();
        if (!comparison.adviceFacts().isBlank()) {
            providerStarted.set(true);
            String advice = generate("Giải thích sự khác biệt giữa hai mẫu sản phẩm theo nhu cầu sử dụng.",
                comparison.adviceFacts(), """
                Giải thích ngắn ý nghĩa của các thông số đã cho. Có thể gọi là mẫu thứ nhất và mẫu thứ hai.
                Hệ thống sẽ trình bày thông số chi tiết. Không lặp lại thông số, suy đoán hay thêm tính năng mới.
                """);
            return advice == null ? base : new ChatResponse(base.answer() + "\n\n" + advice, base.products(),
                base.suggestions(), "ai", base.context(), base.intent());
        }

        String lookup = comparison.unresolvedQuery();
        String brand = catalog.names().brandIn(lookup);
        if (brand == null) return base;
        var eligible = products.findAvailableCatalogIds(null, null, null, null, brand, null);
        if (eligible.isEmpty()) return base;
        providerStarted.set(true);
        var ids = recommendations.findChatProducts(lookup, eligible, store);
        var candidates = recommendations.visibleChatProducts(ids, product -> product.getStockQuantity() > 0
                && !product.getId().equals(base.context().comparisonProductId())).stream()
            .limit(2).map(product -> product.getName()).collect(Collectors.joining(", "));
        if (candidates.isBlank()) return base;
        return new ChatResponse(base.answer() + "\nBạn có muốn đối chiếu với một trong các mẫu shop có: "
            + candidates + "?", base.products(), base.suggestions(), base.mode(), base.context(), base.intent());
    }

    private List<Document> searchKnowledge(String query, AtomicBoolean providerStarted) {
        providerStarted.set(true);
        return search(query, 3, KNOWLEDGE_SIMILARITY, new FilterExpressionBuilder().eq("type", "KNOWLEDGE"),
            "KNOWLEDGE");
    }

    private static String reference(List<Document> knowledge) {
        return knowledge.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
    }

    private String generate(String query, String reference, String extraInstructions) {
        var generated = chat.prompt()
            .system(spec -> spec.text("{instructions}")
                .param("instructions", systemPrompt + "\n" + extraInstructions + "\n" + answerConverter.getFormat()))
            .user("""
            Nội dung tìm kiếm (đã lọc): %s
            Kiến thức tham khảo:
            %s
            """.formatted(query, reference)).call().chatResponse();
        var generation = generated == null || generated.getResults().isEmpty() ? null : generated.getResult();
        String finishReason = generation == null ? null : generation.getMetadata().getFinishReason();
        log.debug("Chatbot Gemini finishReason={}", finishReason);
        String content = generation == null ? null : generation.getOutput().getText();
        ChatAnswer answer;
        try {
            answer = content == null || content.isBlank() ? null : answerConverter.convert(content);
        } catch (RuntimeException e) {
            log.debug("Chatbot bỏ câu trả lời AI vì không đọc được JSON (finishReason={})", finishReason);
            return null;
        }
        if (answer == null || answer.answer() == null || answer.answer().isBlank()) return null;
        String normalizedAnswer = RuleBasedChatbotService.normalize(answer.answer());
        if (INTERNAL_LANGUAGE.matcher(normalizedAnswer).find() || PRODUCT_CLAIM.matcher(normalizedAnswer).find()
                || catalog.names().mentionsProduct(answer.answer())) {
            log.debug("Chatbot bỏ câu trả lời AI vì có nội dung nội bộ hoặc thông tin sản phẩm");
            return null;
        }
        return answer.answer();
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

    public record ChatAnswer(String answer) {}
}
