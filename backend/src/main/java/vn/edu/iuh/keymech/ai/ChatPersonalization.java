package vn.edu.iuh.keymech.ai;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import vn.edu.iuh.keymech.config.AppProperties;
import vn.edu.iuh.keymech.dto.ChatProductResponse;
import vn.edu.iuh.keymech.dto.ChatRequest;
import vn.edu.iuh.keymech.dto.ChatResponse;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.repository.ChatProductRepository;
import vn.edu.iuh.keymech.security.AppUserDetails;
import vn.edu.iuh.keymech.tracking.ProfileService;
import vn.edu.iuh.keymech.tracking.ProfileService.InterestProfile;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatPersonalization {
    private static final Pattern OPEN_RECOMMENDATION = Pattern.compile(
        "^(?:goi y|tu van) (?:cho minh|cho toi|cho em)(?: (?:mot cai )?phu hop)?$");

    private final AppProperties properties;
    private final ProfileService profiles;
    private final ChatProductRepository products;
    private final RuleBasedChatbotService rule;

    public Optional<ChatResponse> recommend(ChatRequest request, Principal principal, String visitorId) {
        if (!properties.chatbot().personalization() || request.context() != null
                || !OPEN_RECOMMENDATION.matcher(normalizedQuestion(request.message())).matches()) {
            return Optional.empty();
        }
        Long userId = null;
        if (principal != null) {
            if (!(principal instanceof Authentication authentication)
                    || !(authentication.getPrincipal() instanceof AppUserDetails user)
                    || !"CUSTOMER".equals(user.getRole())) {
                return Optional.empty();
            }
            userId = user.getId();
        }
        try {
            return Optional.of(recommendFrom(profiles.getProfile(userId, visitorId)));
        } catch (DataAccessException error) {
            log.debug("Không thể tải gợi ý theo sở thích ({})", error.getClass().getSimpleName());
            return Optional.of(askPreferences());
        }
    }

    private static String normalizedQuestion(String message) {
        return RuleBasedChatbotService.normalize(message).strip().replaceFirst("[?.!]+$", "").strip();
    }

    private ChatResponse askPreferences() {
        return new ChatResponse("Bạn muốn layout nào và ngân sách khoảng bao nhiêu?",
            List.of(), rule.clarify().suggestions(), "rule", null, "clarify");
    }

    private ChatResponse recommendFrom(InterestProfile profile) {
        if (profile.categories().isEmpty() && profile.layouts().isEmpty()
                && profile.switchTypes().isEmpty() && profile.brands().isEmpty()) {
            return askPreferences();
        }
        var matches = products.findInterestMatches(profile.categories(), profile.layouts(), profile.switchTypes(),
                profile.brands()).stream()
            .map(product -> new Match(product, reasons(product, profile)))
            .filter(match -> !match.reasons().isEmpty())
            .sorted(Comparator.comparingInt((Match match) -> match.reasons().size()).reversed()
                .thenComparing(match -> match.product().getPrice())
                .thenComparing(match -> match.product().getId()))
            .limit(3).toList();
        if (matches.isEmpty()) {
            return askPreferences();
        }
        var answer = new StringBuilder("Dựa trên sở thích từ hoạt động gần đây, mình gợi ý các sản phẩm còn hàng sau:");
        for (Match match : matches) {
            answer.append("\n- ").append(match.product().getName()).append(" — phù hợp với ")
                .append(String.join(", ", match.reasons())).append('.');
        }
        var cards = matches.stream().map(match -> ChatProductResponse.from(match.product())).toList();
        return new ChatResponse(answer.toString(), cards, rule.clarify().suggestions(), "rule", null, "recommend");
    }

    private static List<String> reasons(Product product, InterestProfile profile) {
        var reasons = new ArrayList<String>(4);
        addReason(reasons, profile.categories(), "danh mục ", product.getCategory().getName());
        addReason(reasons, profile.layouts(), "layout ", product.getLayout());
        addReason(reasons, profile.switchTypes(), "switch ", product.getSwitchType());
        addReason(reasons, profile.brands(), "thương hiệu ", product.getBrand());
        return reasons;
    }

    private static void addReason(List<String> reasons, List<String> preferences, String label, String value) {
        if (value != null && preferences.stream().anyMatch(value::equalsIgnoreCase)) {
            reasons.add(label + value);
        }
    }

    private record Match(Product product, List<String> reasons) {}
}
