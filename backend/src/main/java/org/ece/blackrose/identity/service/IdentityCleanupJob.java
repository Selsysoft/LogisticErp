package org.ece.blackrose.identity.service;

import java.time.Duration;
import java.time.Instant;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.identity.repository.IdentityRepositories.RefreshTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.RevokedAccessTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasRevokedTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserTokenRepository;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class IdentityCleanupJob {

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final RefreshTokenRepository refreshTokens;
  private final RevokedAccessTokenRepository revokedTokens;
  private final UserTokenRepository userTokens;
  private final SaasRevokedTokenRepository saasRevokedTokens;

  public IdentityCleanupJob(
      JobLock jobLock,
      TenantJobs tenantJobs,
      RefreshTokenRepository refreshTokens,
      RevokedAccessTokenRepository revokedTokens,
      UserTokenRepository userTokens,
      SaasRevokedTokenRepository saasRevokedTokens) {
    this.jobLock = jobLock;
    this.saasRevokedTokens = saasRevokedTokens;
    this.tenantJobs = tenantJobs;
    this.refreshTokens = refreshTokens;
    this.revokedTokens = revokedTokens;
    this.userTokens = userTokens;
  }

  @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1H")
  public void deleteExpiredTokens() {
    jobLock.runExclusive(
        "identity.token-cleanup",
        Duration.ofMinutes(30),
        () -> {
          saasRevokedTokens.deleteExpired(Instant.now());
          tenantJobs.forEachActiveTenant(
              () -> {
                Instant now = Instant.now();
                refreshTokens.deleteExpired(now);
                revokedTokens.deleteExpired(now);
                userTokens.deleteExpired(now);
              });
        });
  }
}
