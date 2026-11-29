package vn.edu.iuh.keymech.ai;

import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

final class ChatQueryEmbeddings implements EmbeddingModel {
    private final EmbeddingModel model;
    private final ThreadLocal<Map<String, float[]>> queries = new ThreadLocal<>();

    ChatQueryEmbeddings(EmbeddingModel model) {
        this.model = model;
    }

    void prepare(String productQuery, String knowledgeQuery) {
        if (productQuery.equals(knowledgeQuery)) {
            queries.set(Map.of(productQuery, model.embed(productQuery)));
            return;
        }
        var embeddings = model.embed(List.of(productQuery, knowledgeQuery));
        queries.set(Map.of(productQuery, embeddings.get(0), knowledgeQuery, embeddings.get(1)));
    }

    void clear() {
        queries.remove();
    }

    @Override
    public float[] embed(String text) {
        var prepared = queries.get();
        var vector = prepared == null ? null : prepared.get(text);
        return vector == null ? model.embed(text) : vector;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        return model.call(request);
    }

    @Override
    public float[] embed(Document document) {
        return model.embed(document);
    }

    @Override
    public List<float[]> embed(List<Document> documents, EmbeddingOptions options, BatchingStrategy strategy) {
        return model.embed(documents, options, strategy);
    }

    @Override
    public int dimensions() {
        return model.dimensions();
    }
}
