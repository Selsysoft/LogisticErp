package org.ece.blackrose.reporting.subscription;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.BranchScope;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserBranchRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AccountMailer;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.Params;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscribableReport;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscriptionRequest;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscriptionResponse;
import org.ece.blackrose.reporting.subscription.SubscribedReportRenderer.Rendered;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.ReportFrequency;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.SubscribedReport;
import org.ece.blackrose.tenant.TenantClock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Zamanlanmış rapor e-postası (DA R.86). Kullanıcı yalnız kendi aboneliklerini yönetir; abone
 * olurken raporun izinleri ve seçilen şirket/iş yeri kapsamı denetlenir. Gönderimde rapor abonenin
 * o anki izinleri ve iş yeri kapsamıyla (güvenlik bağlamı abonenin kimliğiyle kurulur) üretilir ve
 * {@link AccountMailer} ekiyle gönderilir. Kullanıcı pasifse ya da raporun izni/kapsamı düştüyse
 * rapor GÖNDERİLMEZ: abonelik pasife alınır ve kullanıcıya bildirim e-postası gider.
 */
@Service
public class ReportSubscriptionService {

  static final int DEFAULT_PERIOD_DAYS = 30;
  static final int DEFAULT_HOUR = 7;
  private static final Logger log = LoggerFactory.getLogger(ReportSubscriptionService.class);

  private final ReportSubscriptionRepository subscriptions;
  private final UserAccountRepository users;
  private final UserBranchRepository userBranches;
  private final BranchScopeService scope;
  private final SubscribedReportRenderer renderer;
  private final AccountMailer mailer;
  private final TenantClock clock;

  public ReportSubscriptionService(
      ReportSubscriptionRepository subscriptions,
      UserAccountRepository users,
      UserBranchRepository userBranches,
      BranchScopeService scope,
      SubscribedReportRenderer renderer,
      AccountMailer mailer,
      TenantClock clock) {
    this.subscriptions = subscriptions;
    this.users = users;
    this.userBranches = userBranches;
    this.scope = scope;
    this.renderer = renderer;
    this.mailer = mailer;
    this.clock = clock;
  }

  // --- kullanıcının kendi abonelikleri

  @Transactional(readOnly = true)
  public List<SubscriptionResponse> mine() {
    return subscriptions.findByUserIdOrderByCreatedAt(currentUserId()).stream()
        .map(SubscriptionResponse::of)
        .toList();
  }

  /** Oturumdaki kullanıcının abone olabileceği raporlar. */
  @Transactional(readOnly = true)
  public List<SubscribableReport> subscribable() {
    Set<Permission> held = permissionsOf(currentUserId());
    return Arrays.stream(SubscribedReport.values())
        .filter(r -> r.allowedFor(held))
        .map(r -> new SubscribableReport(r, r.title(), r.periodic()))
        .toList();
  }

  @Transactional
  public SubscriptionResponse create(SubscriptionRequest request) {
    ReportSubscription subscription = new ReportSubscription(currentUserId());
    apply(subscription, request);
    return SubscriptionResponse.of(subscriptions.save(subscription));
  }

  @Transactional
  public SubscriptionResponse update(UUID id, SubscriptionRequest request) {
    ReportSubscription subscription = own(id);
    apply(subscription, request);
    return SubscriptionResponse.of(subscription);
  }

  @Transactional
  public void delete(UUID id) {
    own(id).markDeleted();
  }

  private void apply(ReportSubscription subscription, SubscriptionRequest r) {
    if (!r.reportKey().allowedFor(permissionsOf(subscription.getUserId()))) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "REPORT_NOT_ALLOWED", "Bu rapor için yetkiniz yok.");
    }
    boolean weekly = r.frequency() == ReportFrequency.WEEKLY;
    boolean monthly = r.frequency() == ReportFrequency.MONTHLY;
    if (weekly != (r.dayOfWeek() != null) || monthly != (r.dayOfMonth() != null)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SCHEDULE_INVALID",
          "Haftalıkta haftanın günü, aylıkta ayın günü verilmeli; diğerlerinde boş kalmalıdır.");
    }
    Params p = r.params() == null ? new Params(null, null, null) : r.params();
    if (p.companyId() != null) {
      scope.requireCompanyVisible(p.companyId());
    }
    if (p.branchId() != null) {
      scope.requireVisible(p.branchId());
    }
    subscription.update(
        r.reportKey(),
        p.companyId(),
        p.branchId(),
        p.periodDays() == null ? DEFAULT_PERIOD_DAYS : p.periodDays(),
        r.format(),
        r.frequency(),
        r.dayOfWeek(),
        r.dayOfMonth(),
        r.hour() == null ? DEFAULT_HOUR : r.hour(),
        r.active() == null || r.active());
  }

  private ReportSubscription own(UUID id) {
    UUID user = currentUserId();
    return subscriptions
        .findById(id)
        .filter(s -> s.getUserId().equals(user))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "SUBSCRIPTION_NOT_FOUND", "Abonelik bulunamadı."));
  }

  // --- gönderim (zamanlanmış iş; geçerli kiracıda)

  /** Saati gelmiş etkin abonelikleri gönderir; gönderilen e-posta sayısını döner. */
  public int sendDue(LocalDateTime now) {
    int sent = 0;
    for (ReportSubscription s : subscriptions.findByActiveTrue()) {
      LocalDate lastDay = s.getLastSentAt() == null ? null : clock.dateOf(s.getLastSentAt());
      if (due(s, now, lastDay) && deliver(s, now.toLocalDate())) {
        sent++;
      }
    }
    return sent;
  }

  /**
   * Gün başına en çok bir gönderim; saati (firmanın saatiyle) geçmiş olmalı. Aylıkta ay kısa ise
   * ayın son günü gönderilir.
   */
  static boolean due(ReportSubscription s, LocalDateTime now, LocalDate lastSentDay) {
    LocalDate today = now.toLocalDate();
    if (now.getHour() < s.getSendHour() || (lastSentDay != null && !lastSentDay.isBefore(today))) {
      return false;
    }
    return switch (s.getFrequency()) {
      case DAILY -> true;
      case WEEKLY -> today.getDayOfWeek().getValue() == s.getDayOfWeek();
      case MONTHLY -> today.getDayOfMonth() == Math.min(s.getDayOfMonth(), today.lengthOfMonth());
    };
  }

  /** Tek aboneliği hemen üretip gönderir; yetkisizse pasife alır. Gönderildiyse {@code true}. */
  public boolean deliver(ReportSubscription s, LocalDate today) {
    Optional<UserAccount> found = users.findById(s.getUserId());
    if (found.isEmpty() || found.get().getStatus() != UserStatus.ACTIVE) {
      deactivate(s, null, "Kullanıcı etkin değil.");
      return false;
    }
    UserAccount user = found.get();
    Set<Permission> held = user.getEffectivePermissions();
    if (user.isMustChangePassword() || !s.getReportKey().allowedFor(held)) {
      deactivate(s, user, "Rapor için yetkiniz kalmadı.");
      return false;
    }
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(authentication(user, held));
    SecurityContextHolder.setContext(context);
    Rendered file;
    try {
      file = renderer.render(s, today);
    } catch (BusinessException ex) {
      if (ex.getStatus() == HttpStatus.FORBIDDEN || ex.getStatus() == HttpStatus.NOT_FOUND) {
        deactivate(s, user, "Raporun şirket/iş yeri kapsamı artık size açık değil.");
      } else {
        log.warn("Abonelik raporu üretilemedi: {} {}", s.getId(), ex.getCode());
      }
      return false;
    } catch (RuntimeException ex) {
      // Tek aboneliğin hatası diğer abonelikleri durdurmaz; bir sonraki saatte yeniden denenir.
      log.warn("Abonelik raporu üretilemedi: {}", s.getId(), ex);
      return false;
    } finally {
      SecurityContextHolder.setContext(previous);
    }
    boolean accepted =
        mailer.sendNoticeWithAttachment(
            user.getEmail(),
            "Zamanlanmış rapor: " + s.getReportKey().title(),
            "Abone olduğunuz \""
                + s.getReportKey().title()
                + "\" raporu ektedir ("
                + file.rowCount()
                + " satır).\nAbonelikleri Hesabım ekranından değiştirebilirsiniz.\n",
            new AccountMailer.Attachment(file.fileName(), file.contentType(), file.content()));
    if (!accepted) {
      log.warn("Abonelik e-postası gönderilemedi: {}", s.getId());
      return false;
    }
    s.sent(Instant.now());
    subscriptions.save(s);
    return true;
  }

  private void deactivate(ReportSubscription s, UserAccount user, String reason) {
    s.deactivate(reason);
    subscriptions.save(s);
    if (user != null) {
      mailer.sendNotice(
          user.getEmail(),
          "Rapor aboneliğiniz durduruldu: " + s.getReportKey().title(),
          reason
              + " Abonelik pasife alındı; yetkiniz geri gelince Hesabım ekranından açabilirsiniz.");
    }
  }

  /** Oturum açmış gibi kimlik: izinler ve iş yeri kapsamı JWT dönüştürücüsüyle aynı kurulur. */
  private UsernamePasswordAuthenticationToken authentication(
      UserAccount user, Set<Permission> held) {
    Set<UUID> allowed =
        user.getBranchScope() == BranchScope.LIMITED
            ? Set.copyOf(userBranches.branchIdsOf(user.getId()))
            : null;
    AuthenticatedUser principal =
        new AuthenticatedUser(user.getId(), user.getEmail(), UUID.randomUUID(), null, allowed);
    return new UsernamePasswordAuthenticationToken(
        principal, null, held.stream().map(p -> new SimpleGrantedAuthority(p.name())).toList());
  }

  private Set<Permission> permissionsOf(UUID userId) {
    return users.findById(userId).map(UserAccount::getEffectivePermissions).orElseGet(Set::of);
  }

  private static UUID currentUserId() {
    return AuthenticatedUser.require().id();
  }
}
