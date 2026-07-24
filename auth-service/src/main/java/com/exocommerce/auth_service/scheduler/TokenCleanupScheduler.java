package com.exocommerce.auth_service.scheduler;

import com.exocommerce.auth_service.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TokenCleanupScheduler {

    private final RefreshTokenService refreshTokenService;

    /**
     * Cleanup expired refresh tokens every day at 2 AM
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void cleanupExpiredTokens() {
        log.info("Starting cleanup of expired refresh tokens...");
        try {
            refreshTokenService.deleteExpiredTokens();
            log.info("Expired refresh tokens cleanup completed successfully");
        } catch (Exception e) {
            log.error("Error during refresh token cleanup", e);
        }
    }
}
