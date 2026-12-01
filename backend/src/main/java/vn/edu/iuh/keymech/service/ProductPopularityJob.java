package vn.edu.iuh.keymech.service;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.repository.RecommendationRepository;

@Component
@EnableScheduling
public class ProductPopularityJob {
    private final RecommendationRepository recommendations;

    public ProductPopularityJob(RecommendationRepository recommendations) {
        this.recommendations = recommendations;
    }

    @Scheduled(initialDelay = 1_000, fixedDelay = 300_000)
    @Transactional
    public void refresh() {
        recommendations.refreshPopularity();
        recommendations.refreshAffinities();
    }
}
