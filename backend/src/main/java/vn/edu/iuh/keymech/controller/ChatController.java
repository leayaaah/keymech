package vn.edu.iuh.keymech.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;
import vn.edu.iuh.keymech.ai.ChatPersonalization;
import vn.edu.iuh.keymech.ai.ChatbotService;
import vn.edu.iuh.keymech.dto.ChatFeedbackRequest;
import vn.edu.iuh.keymech.dto.ChatMessageResponse;
import vn.edu.iuh.keymech.dto.ChatRequest;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.service.ChatRateLimiter;
import vn.edu.iuh.keymech.util.SessionKeys;

@RestController
@RequestMapping("/api/chat")
@Slf4j
public class ChatController {
    private static final int HISTORY_MESSAGES = 20;

    private final ChatbotService chatbot;
    private final ChatRateLimiter rateLimiter;

    private final ChatPersonalization personalization;

    public ChatController(ChatbotService chatbot, ChatRateLimiter rateLimiter, ChatPersonalization personalization) {
        this.chatbot = chatbot;
        this.rateLimiter = rateLimiter;
        this.personalization = personalization;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> ask(@Valid @RequestBody ChatRequest request, HttpServletRequest http, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            rateLimiter.checkAndRecord(session, http.getRemoteAddr());
            long startedAt = System.nanoTime();
            UUID answerId = UUID.randomUUID();
            ChatResponse response = personalization.recommend(request, http.getUserPrincipal(),
                (String) session.getAttribute(SessionKeys.VISITOR_ID))
                .orElseGet(() -> chatbot.reply(request.message(), request.context())).withAnswerId(answerId);
            log.debug("Chatbot response answerId={} mode={} intent={} durationMs={} cards={}",
                answerId, response.mode(), response.intent(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt),
                response.products().size());
            List<ChatMessageResponse> history = new ArrayList<>(history(session));
            history.add(new ChatMessageResponse("user", request.message()));
            history.add(new ChatMessageResponse("assistant", response.answer(), answerId, null));
            if (history.size() > HISTORY_MESSAGES) {
                history = new ArrayList<>(history.subList(history.size() - HISTORY_MESSAGES, history.size()));
            }
            session.setAttribute(SessionKeys.CHAT_HISTORY, history);
            var feedback = new LinkedHashMap<>(feedback(session));
            feedback.put(answerId, new Feedback(response.mode(), response.intent(), null));
            if (feedback.size() > HISTORY_MESSAGES / 2) feedback.pollFirstEntry();
            session.setAttribute(SessionKeys.CHAT_FEEDBACK, feedback);
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/feedback")
    public ResponseEntity<Void> feedback(@Valid @RequestBody ChatFeedbackRequest request, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            var feedback = new LinkedHashMap<>(feedback(session));
            var known = feedback.get(request.answerId());
            if (known == null) throw new ResourceNotFoundException("Câu trả lời không còn trong phiên hiện tại.");
            if (known.correct() == null) {
                feedback.put(request.answerId(), new Feedback(known.mode(), known.intent(), request.correct()));
                session.setAttribute(SessionKeys.CHAT_FEEDBACK, feedback);
                log.info("Chatbot feedback answerId={} mode={} intent={} correct={}",
                    request.answerId(), known.mode(), known.intent(), request.correct());
            }
            return ResponseEntity.noContent().build();
        }
    }

    @GetMapping("/history")
    public ResponseEntity<List<ChatMessageResponse>> historyResponse(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            var feedback = feedback(session);
            return ResponseEntity.ok(history(session).stream().map(message -> {
                var rated = message.answerId() == null ? null : feedback.get(message.answerId());
                return rated == null ? message
                    : new ChatMessageResponse(message.role(), message.content(), message.answerId(), rated.correct());
            }).toList());
        }
    }

    @SuppressWarnings("unchecked")
    private List<ChatMessageResponse> history(HttpSession session) {
        List<ChatMessageResponse> saved = (List<ChatMessageResponse>) session.getAttribute(SessionKeys.CHAT_HISTORY);
        return saved == null ? List.of() : List.copyOf(saved);
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Feedback> feedback(HttpSession session) {
        var saved = (Map<UUID, Feedback>) session.getAttribute(SessionKeys.CHAT_FEEDBACK);
        return saved == null ? Map.of() : saved;
    }

    private record Feedback(String mode, String intent, Boolean correct) {}
}
