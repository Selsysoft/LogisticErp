package org.ece.blackrose.personnel.perdiem;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.repository.FinanceRepositories.CurrencyRepository;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.TariffRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.TariffResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemRepositories.PerDiemTariffRepository;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Harcırah tarifesi (P8-B3, 9.2): şirket + kapsam başına geçerlilik tarihli tek kayıt. Yeni tarife
 * açık uçlu eskisini bir gün önce kapatır; başka çakışma 422 {@code PER_DIEM_TARIFF_OVERLAP}.
 * Şirket kapsamı sunucuda: kısıtlı kullanıcı yalnız görünür şirketlerinin tarifesini görür/yazar.
 */
@Service
public class PerDiemTariffService {

  private static final LocalDate OPEN_END = LocalDate.of(9999, 12, 31);

  private final PerDiemTariffRepository tariffs;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final CurrencyRepository currencies;

  public PerDiemTariffService(
      PerDiemTariffRepository tariffs,
      BranchScopeService scope,
      CompanyResolver companies,
      CurrencyRepository currencies) {
    this.tariffs = tariffs;
    this.scope = scope;
    this.companies = companies;
    this.currencies = currencies;
  }

  @Transactional(readOnly = true)
  public List<TariffResponse> list() {
    boolean all = !scope.limited();
    List<UUID> visible = all ? List.of(BranchFilter.NONE) : scope.visibleCompanyIds();
    return tariffs.visible(all, visible.isEmpty() ? List.of(BranchFilter.NONE) : visible).stream()
        .map(PerDiemTariffService::toResponse)
        .toList();
  }

  @Transactional
  public TariffResponse create(TariffRequest request) {
    UUID companyId =
        request.companyId() == null ? companies.defaultCompanyId() : request.companyId();
    scope.requireCompanyVisible(companyId);
    PerDiemTariff tariff = new PerDiemTariff(companyId);
    write(tariff, companyId, request);
    return toResponse(tariffs.save(tariff));
  }

  @Transactional
  public TariffResponse update(UUID id, TariffRequest request) {
    PerDiemTariff tariff = find(id);
    UUID companyId = request.companyId() == null ? tariff.getCompanyId() : request.companyId();
    scope.requireCompanyVisible(companyId);
    write(tariff, companyId, request);
    return toResponse(tariffs.save(tariff));
  }

  /** Silme yok: {@code deleted = true}; onaylı hak edişler tutarını kendisi taşır. */
  @Transactional
  public void delete(UUID id) {
    PerDiemTariff tariff = find(id);
    tariff.markDeleted();
    tariffs.save(tariff);
  }

  private PerDiemTariff find(UUID id) {
    PerDiemTariff tariff =
        tariffs
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "PER_DIEM_TARIFF_NOT_FOUND",
                        "Harcırah tarifesi bulunamadı."));
    if (scope.limited() && !scope.visibleCompanyIds().contains(tariff.getCompanyId())) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "PER_DIEM_TARIFF_NOT_FOUND", "Harcırah tarifesi bulunamadı.");
    }
    return tariff;
  }

  private void write(PerDiemTariff tariff, UUID companyId, TariffRequest request) {
    if (request.validTo() != null && request.validTo().isBefore(request.validFrom())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_TARIFF_RANGE",
          "Geçerlilik bitişi başlangıçtan önce olamaz.");
    }
    String currency =
        request.currency() == null
            ? PerDiemMath.defaultCurrency(request.scope())
            : request.currency();
    if (!currencies.existsById(currency)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CURRENCY_UNKNOWN",
          "Para birimi listede yok: " + currency + ".");
    }
    closeOpenPredecessor(tariff.getId(), companyId, request.scope(), request.validFrom());
    LocalDate end = request.validTo() == null ? OPEN_END : request.validTo();
    if (!tariffs
        .overlapping(companyId, request.scope(), tariff.getId(), request.validFrom(), end)
        .isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_TARIFF_OVERLAP",
          "Bu şirket ve kapsam için aynı dönemde başka bir tarife var.");
    }
    tariff.apply(
        companyId,
        request.kind(),
        request.scope(),
        request.amount(),
        currency,
        request.validFrom(),
        request.validTo(),
        blankToNull(request.note()));
  }

  /** Daha önce başlamış açık uçlu tarife yenisinin başlangıcından bir gün önce kapanır. */
  private void closeOpenPredecessor(
      UUID self, UUID companyId, TariffScope tariffScope, LocalDate validFrom) {
    for (PerDiemTariff other :
        tariffs.overlapping(companyId, tariffScope, self, validFrom, validFrom)) {
      if (other.getValidTo() == null && other.getValidFrom().isBefore(validFrom)) {
        other.closeAt(validFrom.minusDays(1));
        tariffs.saveAndFlush(other);
      }
    }
  }

  static TariffResponse toResponse(PerDiemTariff t) {
    return new TariffResponse(
        t.getId(),
        t.getCompanyId(),
        t.getKind(),
        t.getScope(),
        t.getAmount(),
        t.getCurrency(),
        t.getValidFrom(),
        t.getValidTo(),
        t.getNote());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
