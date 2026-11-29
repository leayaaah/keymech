package vn.edu.iuh.keymech.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.edu.iuh.keymech.ai.ChatPersonalization;
import vn.edu.iuh.keymech.ai.ChatbotService;
import vn.edu.iuh.keymech.dto.ChatContext;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.exception.GlobalExceptionHandler;
import vn.edu.iuh.keymech.exception.RateLimitedException;
import vn.edu.iuh.keymech.service.ChatRateLimiter;
import tools.jackson.databind.ObjectMapper;

class ChatControllerTest {

    private final ChatbotService chatbot = org.mockito.Mockito.mock(ChatbotService.class);
    private final ChatRateLimiter limiter = org.mockito.Mockito.mock(ChatRateLimiter.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ChatController(chatbot, limiter, org.mockito.Mockito.mock(ChatPersonalization.class)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("TC-BOT-01: gửi câu hỏi và đọc lại lịch sử trong Session")
    void ask_success_storesSessionHistory() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(chatbot.reply("Phím 75%", null))
            .thenReturn(new ChatResponse("Đây là gợi ý", List.of(), List.of(), "rule"));

        mvc.perform(post("/api/chat").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Phím 75%\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mode").value("rule"));
        mvc.perform(get("/api/chat/history").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].role").value("user"))
            .andExpect(jsonPath("$[1].content").value("Đây là gợi ý"));
    }

    @Test
    @DisplayName("TC-BOT-16: câu hỏi rỗng trả 400")
    void ask_blankMessage_returnsValidationError() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        verify(chatbot, never()).reply(anyString(), any());
    }

    @Test
    void ask_rejectsInvalidContext() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"message":"Dưới 3tr có không","context":{"layout":"75%","budget":-1,"switchName":"<invalid>"}}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        verify(chatbot, never()).reply(anyString(), any(ChatContext.class));
    }

    @Test
    @DisplayName("TC-BOT-13: vượt giới hạn trả 429")
    void ask_rateLimited_returns429() throws Exception {
        org.mockito.Mockito.doThrow(new RateLimitedException()).when(limiter)
            .checkAndRecord(any(), anyString());
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Phím cơ\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.error").value("RATE_LIMITED"));
    }

    @Test
    void feedback_keepsFirstVoteAndRejectsOtherSession() throws Exception {
        var session = new MockHttpSession();
        when(chatbot.reply("Phím 75%", null))
            .thenReturn(new ChatResponse("Gợi ý", List.of(), List.of(), "rule"));
        var asked = mvc.perform(post("/api/chat").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Phím 75%\"}")).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String id = new ObjectMapper().readTree(asked).path("answerId").asString();
        String vote = "{\"answerId\":\"" + id + "\",\"correct\":false}";
        mvc.perform(post("/api/chat/feedback").session(new MockHttpSession()).contentType(MediaType.APPLICATION_JSON)
            .content(vote)).andExpect(status().isNotFound());
        mvc.perform(post("/api/chat/feedback").session(session).contentType(MediaType.APPLICATION_JSON)
            .content(vote)).andExpect(status().isNoContent());
        mvc.perform(post("/api/chat/feedback").session(session).contentType(MediaType.APPLICATION_JSON)
            .content(vote.replace("false", "true"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/chat/history").session(session))
            .andExpect(jsonPath("$[1].answerId").value(id))
            .andExpect(jsonPath("$[1].correct").value(false));
    }
}
