package vn.edu.iuh.keymech.ai;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.ai.google.genai.embedding.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.mariadb.MariaDBVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.StringUtils;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.service.RecommendationService;

@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("'${app.chatbot.mode:rule}' == 'ai' or ${app.recommendations.index-enabled:false}")
@Conditional(ChatbotAiConfig.GeminiKeyConfigured.class)
class ChatbotAiConfig {

    static class GeminiKeyConfigured implements org.springframework.context.annotation.Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("spring.ai.google.genai.api-key"));
        }
    }

    @Bean
    Client geminiClient(@Value("${spring.ai.google.genai.api-key}") String key,
                        @Value("${app.chatbot.timeout-seconds}") int timeoutSeconds) {
        return Client.builder().apiKey(key).vertexAI(false)
            .httpOptions(HttpOptions.builder().timeout(Math.multiplyExact(timeoutSeconds, 1_000))
                .retryOptions(HttpRetryOptions.builder().attempts(1)).build())
            .build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.chatbot.mode", havingValue = "ai")
    ChatClient chatbotChatClient(Client geminiClient,
                                @Value("${spring.ai.google.genai.chat.model}") String model,
                                @Value("${spring.ai.google.genai.chat.temperature}") double temperature) {
        var options = GoogleGenAiChatOptions.builder().model(model).temperature(temperature)
            .useCachedContent(false).maxOutputTokens(640).responseMimeType("application/json");
        if (model.startsWith("gemini-3") && model.contains("-flash")) {
            options.thinkingLevel(GoogleGenAiThinkingLevel.MINIMAL);
        }
        return ChatClient.create(GoogleGenAiChatModel.builder().genAiClient(geminiClient)
            .options(options.build()).retryTemplate(noRetry()).build());
    }

    @Bean(defaultCandidate = false)
    ChatQueryEmbeddings chatbotEmbeddings(Client geminiClient,
                                   @Value("${spring.ai.google.genai.embedding.text.model}") String model,
                                   @Value("${spring.ai.google.genai.embedding.text.dimensions}") int dimensions) {
        var connection = GoogleGenAiEmbeddingConnectionDetails.builder().genAiClient(geminiClient).build();
        var options = GoogleGenAiTextEmbeddingOptions.builder().model(model).dimensions(dimensions).build();
        return new ChatQueryEmbeddings(new GoogleGenAiTextEmbeddingModel(connection, options, noRetry()));
    }

    @Bean
    VectorStore chatbotVectorStore(JdbcTemplate jdbc, @Qualifier("chatbotEmbeddings") ChatQueryEmbeddings embeddings,
                                   @Value("${spring.ai.google.genai.embedding.text.dimensions}") int dimensions) {
        return MariaDBVectorStore.builder(jdbc, embeddings).dimensions(dimensions)
            .distanceType(MariaDBVectorStore.MariaDBDistanceType.COSINE).initializeSchema(false).build();
    }

    private RetryTemplate noRetry() {
        return new RetryTemplate(RetryPolicy.builder().maxRetries(0).build());
    }

    @Bean(destroyMethod = "shutdownNow", defaultCandidate = false)
    @ConditionalOnProperty(name = "app.chatbot.mode", havingValue = "ai")
    ExecutorService chatbotAiExecutor() {
        return new ThreadPoolExecutor(0, 4, 30, TimeUnit.SECONDS, new SynchronousQueue<>(),
            Thread.ofPlatform().name("chatbot-ai-", 1).factory());
    }

    @Bean(destroyMethod = "shutdownNow", defaultCandidate = false)
    ExecutorService chatbotIndexExecutor() {
        return Executors.newSingleThreadExecutor(Thread.ofPlatform().name("chatbot-index").factory());
    }

    @Bean
    @Primary
    @ConditionalOnProperty(name = "app.chatbot.mode", havingValue = "ai")
    AiChatbotService aiChatbotService(RuleBasedChatbotService rule, ChatProductRepository products,
                                      ChatCatalog catalog, VectorStore store, ChatClient chatClient,
                                      RecommendationService recommendations,
                                      @Qualifier("chatbotEmbeddings") ChatQueryEmbeddings embeddings,
                                      @Qualifier("chatbotAiExecutor") ExecutorService executor,
                                      @Value("${app.chatbot.timeout-seconds}") int timeoutSeconds) {
        return new AiChatbotService(rule, products, catalog, store, chatClient, embeddings, executor, timeoutSeconds,
            recommendations);
    }

    @Bean
    ProductIndexer productIndexer(ChatProductRepository products, VectorStore store, JdbcTemplate jdbc,
                                  PlatformTransactionManager transactions) {
        return new ProductIndexer(products, store, jdbc, transactions);
    }
}
