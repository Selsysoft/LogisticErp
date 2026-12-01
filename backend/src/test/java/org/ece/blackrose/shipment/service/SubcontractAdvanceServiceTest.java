package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.SubcontractAdvance;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Kind;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Status;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.repository.SubcontractAdvanceRepository;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.CreateSubcontractAdvanceRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Taşeron avansının hata ve uyarı dalları (P6-B8). */
class SubcontractAdvanceServiceTest {

  private static final UUID SHIPMENT = UUID.randomUUID();
  private static final UUID LEG = UUID.randomUUID();
  private static final UUID CARRIER = UUID.randomUUID();
  private static final UUID BRANCH = UUID.randomUUID();
  private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

  private final ShipmentService shipments = mock(ShipmentService.class);
  private final ShipmentLegRepository legs = mock(ShipmentLegRepository.class);
  private final SubcontractAdvanceRepository advances = mock(SubcontractAdvanceRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final Shipment shipment = mock(Shipment.class);
  private final ShipmentLeg leg = mock(ShipmentLeg.class);
  private final AccountAccess access = mock(AccountAccess.class);

  private SubcontractAdvanceService service;

  @BeforeEach
  void setUp() {
    service =
        new SubcontractAdvanceService(
            shipments,
            legs,
            advances,
            accounts,
            mock(FundService.class),
            mock(FundAccountRepository.class),
            mock(SettlementService.class),
            mock(LedgerService.class),
            mock(CompanyResolver.class),
            mock(CompanyIdentityRule.class),
            access,
            mock(AuditService.class));
    when(legs.findById(LEG)).thenReturn(Optional.of(leg));
    when(leg.getShipmentId()).thenReturn(SHIPMENT);
    when(leg.getCarrierAccountId()).thenReturn(CARRIER);
    when(shipments.lock(SHIPMENT)).thenReturn(shipment);
    when(shipments.get(SHIPMENT)).thenReturn(shipment);
    when(shipment.getStatus()).thenReturn(ShipmentStatus.PLANNED);
    when(shipment.getBranchId()).thenReturn(BRANCH);
    when(shipment.getId()).thenReturn(SHIPMENT);
    when(accounts.findById(any())).thenReturn(Optional.of(mock(Account.class)));
    when(access.usableLocked(any())).thenReturn(mock(Account.class));
  }

  private static CreateSubcontractAdvanceRequest fuel(UUID station, UUID fund) {
    return new CreateSubcontractAdvanceRequest(
        Kind.FUEL, Money.of("100", "TRY"), fund, station, DAY, null, " ");
  }

  private static SubcontractAdvance advance(UUID carrier) {
    return new SubcontractAdvance(
        new SubcontractAdvance.Values(
            UUID.randomUUID(),
            BRANCH,
            SHIPMENT,
            LEG,
            carrier,
            Kind.FUEL,
            Money.of("100", "TRY"),
            null,
            null,
            UUID.randomUUID(),
            DAY,
            null,
            null));
  }

  private static String code(Runnable call) {
    try {
      call.run();
    } catch (BusinessException ex) {
      return ex.getCode();
    }
    return null;
  }

  @Test
  void gecersizIstekler() {
    assertThat(code(() -> service.create(LEG, fuel(UUID.randomUUID(), null), " ")))
        .isEqualTo("IDEMPOTENCY_KEY_INVALID");
    assertThat(code(() -> service.create(LEG, fuel(UUID.randomUUID(), null), "x".repeat(101))))
        .isEqualTo("IDEMPOTENCY_KEY_INVALID");
    assertThat(code(() -> service.create(LEG, fuel(null, null), null)))
        .isEqualTo("ADVANCE_SOURCE_INVALID");
    assertThat(code(() -> service.create(LEG, fuel(UUID.randomUUID(), UUID.randomUUID()), null)))
        .isEqualTo("ADVANCE_SOURCE_INVALID");
    when(leg.getCarrierAccountId()).thenReturn(null);
    assertThat(code(() -> service.create(LEG, fuel(UUID.randomUUID(), null), null)))
        .isEqualTo("LEG_NOT_SUBCONTRACTED");
  }

  @Test
  void ayniAnahtarYarisi409() {
    DataIntegrityViolationException race =
        new DataIntegrityViolationException(
            "dup", new SQLException(SubcontractAdvanceService.IDEMPOTENCY_INDEX));
    when(advances.findByIdempotencyKey("k")).thenReturn(Optional.empty());
    when(advances.saveAndFlush(any())).thenThrow(race);
    assertThat(code(() -> service.create(LEG, fuel(UUID.randomUUID(), null), "k")))
        .isEqualTo("IDEMPOTENCY_IN_PROGRESS");
    DataIntegrityViolationException other =
        new DataIntegrityViolationException("other", new SQLException("başka"));
    // Önceki saplama atar; when(...) çağrıyı yürütürdü, bu yüzden doThrow.
    doThrow(other).when(advances).saveAndFlush(any());
    assertThatThrownBy(() -> service.create(LEG, fuel(UUID.randomUUID(), null), "k"))
        .isSameAs(other);
  }

  @Test
  void uyariDallari() {
    Map<UUID, String> names = Map.of(CARRIER, "Taşeron A");
    SubcontractAdvance open = advance(CARRIER);
    assertThat(SubcontractAdvanceService.warning(open, ShipmentStatus.PLANNED, leg, names))
        .isNull();
    assertThat(SubcontractAdvanceService.warning(open, ShipmentStatus.PLANNED, null, names))
        .contains("etap silindi");
    when(leg.getCarrierAccountId()).thenReturn(UUID.randomUUID());
    assertThat(SubcontractAdvanceService.warning(open, ShipmentStatus.PLANNED, leg, names))
        .startsWith("Taşeron A")
        .contains("başka taşerona");
    assertThat(SubcontractAdvanceService.warning(advance(UUID.randomUUID()), null, null, Map.of()))
        .startsWith("Taşeron avansı");
    open.reverse(DAY, "x");
    assertThat(SubcontractAdvanceService.warning(open, ShipmentStatus.CANCELLED, null, names))
        .isNull();
  }

  @Test
  void acikAvansUyarilariVeSilinmisEtap() {
    when(advances.findByShipmentIdAndStatus(SHIPMENT, Status.OPEN)).thenReturn(List.of());
    assertThat(service.openWarnings(SHIPMENT, ShipmentStatus.CANCELLED)).isEmpty();
    SubcontractAdvance open = advance(CARRIER);
    when(advances.findByShipmentIdAndStatus(SHIPMENT, Status.OPEN)).thenReturn(List.of(open));
    assertThat(service.openWarnings(SHIPMENT, ShipmentStatus.CANCELLED)).hasSize(1);
    assertThat(service.openWarnings(SHIPMENT, ShipmentStatus.PLANNED)).isEmpty();

    // Silinmiş etabın avansları seferden okunur; avansı da yoksa 404.
    UUID gone = UUID.randomUUID();
    when(legs.findById(gone)).thenReturn(Optional.empty());
    when(advances.findByLegIdOrderByAdvanceDateAscCreatedAtAsc(gone)).thenReturn(List.of(open));
    assertThat(service.list(gone).warnings()).hasSize(1);
    UUID none = UUID.randomUUID();
    when(legs.findById(none)).thenReturn(Optional.empty());
    when(advances.findByLegIdOrderByAdvanceDateAscCreatedAtAsc(none)).thenReturn(List.of());
    assertThat(code(() -> service.list(none))).isEqualTo("LEG_NOT_FOUND");
  }

  @Test
  void odemeKaydiDisaridanTersCevrilinceAvansKapanir() {
    UUID settlement = UUID.randomUUID();
    SubcontractAdvance open = advance(CARRIER);
    when(advances.findBySettlementId(settlement)).thenReturn(Optional.of(open));
    service.onSettlementReversed(new SettlementReversedEvent(settlement, DAY, "iptal"));
    assertThat(open.getStatus()).isEqualTo(Status.REVERSED);
    assertThat(open.getReverseReason()).isEqualTo("iptal");
    service.onSettlementReversed(new SettlementReversedEvent(settlement, DAY.plusDays(1), "x"));
    assertThat(open.getReversedOn()).isEqualTo(DAY);
  }

  @Test
  void mahsupYalnizTaseronGiderindeVeCozulebilir() {
    TripCostRepository costs = mock(TripCostRepository.class);
    TenantClock clock = mock(TenantClock.class);
    when(clock.today()).thenReturn(DAY);
    SubcontractAdvanceOffsets offsets = new SubcontractAdvanceOffsets(advances, costs, clock);
    UUID costId = UUID.randomUUID();
    assertThat(offsets.offsetAgainst(costId)).isZero();

    TripCost fuelCost =
        new TripCost(
            SHIPMENT, LEG, CostKind.FUEL, CARRIER, null, Money.of("50", "TRY"), null, "yakıt");
    when(costs.findById(costId)).thenReturn(Optional.of(fuelCost));
    assertThat(offsets.offsetAgainst(costId)).isZero();

    TripCost carrierCost =
        new TripCost(
            SHIPMENT,
            LEG,
            CostKind.SUBCONTRACTOR,
            CARRIER,
            null,
            Money.of("400", "TRY"),
            new BigDecimal("400"),
            "taşeron");
    when(costs.findById(costId)).thenReturn(Optional.of(carrierCost));
    SubcontractAdvance open = advance(CARRIER);
    when(advances.findByLegIdAndCarrierAccountIdAndCurrencyAndStatus(
            LEG, CARRIER, "TRY", Status.OPEN))
        .thenReturn(List.of(open));
    when(advances.findByOffsetCostIdAndStatus(costId, Status.OFFSET)).thenReturn(List.of(open));
    assertThat(offsets.offsetAgainst(costId)).isEqualByComparingTo("100");
    assertThat(open.getStatus()).isEqualTo(Status.OFFSET);
    assertThat(open.getOffsetOn()).isEqualTo(DAY);

    offsets.release(costId);
    assertThat(open.getStatus()).isEqualTo(Status.OPEN);
    assertThat(open.getOffsetCostId()).isNull();
    verify(advances, org.mockito.Mockito.times(2))
        .findByOffsetCostIdAndStatus(costId, Status.OFFSET);
  }
}
