package org.ece.blackrose.shipment.service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EditLevel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StepAction;
import org.ece.blackrose.shipment.web.ShipmentDtos.NextStep;
import org.springframework.http.HttpStatus;

/**
 * Sefer durum geçişlerinin ve duruma göre düzenleme düzeyinin <b>tek</b> kural tablosu (DA-1 1.1,
 * 1.2). Durum ucu ({@code changeStatus}) yalnız {@link StepAction#STATUS} satırlarını uygular;
 * fatura ve kapanış kendi işlemleriyle yapılır. Ekran "sıradaki adım"ı ({@code primary}) ve izin
 * verilmeyen adımların nedenini bu tablodan alır.
 */
public final class ShipmentTransitions {

  /** Koruma koşullarının girdisi; sorgular çağıranda yapılır, tablo saf kalır. */
  public record Facts(
      boolean legsAssigned,
      boolean podRecorded,
      boolean subcontractCostPosted,
      boolean openAccountCosts) {}

  private enum Guard {
    NONE,
    LEGS_ASSIGNED,
    POD,
    NO_POSTED_COST,
    /** Yoldaki iptal: işlenmiş taşeron gideri ve cariye bağlı açık gider olmamalı. */
    NO_COST_ON_ROAD
  }

  private record Rule(ShipmentStatus to, StepAction action, boolean primary, Guard guard) {}

  /**
   * Kısmi bedelle iptal (P4-B1a, D-15): gerçekleşen gider onaylanıp cariye yazılır; işlenmiş ya da
   * açık gider engel değildir. Durum ucunun iptal satırından sonra gelir.
   */
  private static final Rule CANCEL_WITH_COSTS =
      new Rule(ShipmentStatus.CANCELLED, StepAction.CANCEL_WITH_COSTS, false, Guard.NONE);

  private static final Map<ShipmentStatus, List<Rule>> RULES =
      Map.of(
          ShipmentStatus.QUOTED,
          List.of(
              new Rule(ShipmentStatus.PLANNED, StepAction.STATUS, true, Guard.LEGS_ASSIGNED),
              new Rule(ShipmentStatus.CANCELLED, StepAction.STATUS, false, Guard.NO_POSTED_COST)),
          ShipmentStatus.PLANNED,
          List.of(
              new Rule(ShipmentStatus.LOADED, StepAction.STATUS, true, Guard.NONE),
              new Rule(ShipmentStatus.CANCELLED, StepAction.STATUS, false, Guard.NO_POSTED_COST),
              CANCEL_WITH_COSTS),
          ShipmentStatus.LOADED,
          List.of(
              new Rule(ShipmentStatus.IN_TRANSIT, StepAction.STATUS, true, Guard.NONE),
              new Rule(ShipmentStatus.CANCELLED, StepAction.STATUS, false, Guard.NO_POSTED_COST),
              CANCEL_WITH_COSTS),
          ShipmentStatus.IN_TRANSIT,
          List.of(
              new Rule(ShipmentStatus.DELIVERED, StepAction.STATUS, true, Guard.POD),
              new Rule(ShipmentStatus.CANCELLED, StepAction.STATUS, false, Guard.NO_COST_ON_ROAD),
              CANCEL_WITH_COSTS),
          ShipmentStatus.DELIVERED,
          List.of(new Rule(ShipmentStatus.INVOICED, StepAction.INVOICE, true, Guard.NONE)),
          ShipmentStatus.INVOICED,
          List.of(new Rule(ShipmentStatus.CLOSED, StepAction.CLOSE, true, Guard.NONE)));

  private static final Map<ShipmentStatus, EditLevel> EDIT_LEVELS =
      Map.of(
          ShipmentStatus.QUOTED, EditLevel.FULL,
          ShipmentStatus.PLANNED, EditLevel.FULL,
          ShipmentStatus.LOADED, EditLevel.RESTRICTED,
          ShipmentStatus.IN_TRANSIT, EditLevel.RESTRICTED);

  private ShipmentTransitions() {}

  /** Durumdan sonra gelebilecek adımlar; izin verilmeyenin kodu ve Türkçe nedeni doludur. */
  public static List<NextStep> nextSteps(ShipmentStatus from, Facts facts) {
    List<NextStep> steps = new ArrayList<>();
    for (Rule rule : RULES.getOrDefault(from, List.of())) {
      BusinessException blocked = check(rule.guard(), facts);
      steps.add(
          new NextStep(
              rule.to(),
              rule.action(),
              rule.primary(),
              blocked == null,
              blocked == null ? null : blocked.getCode(),
              blocked == null ? null : blocked.getMessage()));
    }
    return steps;
  }

  /** Durum ucundan istenen elle geçişi uygular; izin yoksa ekranın gösterdiği nedenle reddeder. */
  public static void requireManual(ShipmentStatus from, ShipmentStatus to, Facts facts) {
    Rule rule =
        RULES.getOrDefault(from, List.of()).stream()
            .filter(candidate -> candidate.to() == to && candidate.action() == StepAction.STATUS)
            .findFirst()
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.CONFLICT,
                        "SHIPMENT_INVALID_TRANSITION",
                        "Sefer " + from + " durumundan " + to + " durumuna geçemez."));
    BusinessException blocked = check(rule.guard(), facts);
    if (blocked != null) {
      throw blocked;
    }
  }

  /** Kısmi bedelle iptal yalnız planlı, yüklenmiş ve yoldaki seferde; aksi 409. */
  public static void requireCancelWithCosts(ShipmentStatus from) {
    boolean allowed =
        RULES.getOrDefault(from, List.of()).stream()
            .anyMatch(rule -> rule.action() == StepAction.CANCEL_WITH_COSTS);
    if (!allowed) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHIPMENT_INVALID_TRANSITION",
          "Sefer " + from + " durumunda kısmi bedelle iptal edilemez.");
    }
  }

  /** Durum kaydı notunun sütun sınırı ({@code shipment_event.message}). */
  private static final int NOTE_LIMIT = 500;

  /**
   * Kapanışın eksik denetimi (P5-B5 kuralları, P5-B6): kapanışı engellemez, cariye yazımın koşulu
   * değildir; eksikler kapanış durum kaydının notu olur. Eksik yoksa not boştur.
   */
  public static String closeNote(List<String> missingLabels) {
    if (missingLabels == null || missingLabels.isEmpty()) {
      return null;
    }
    String note = "Eksiklerle kapandı: " + String.join("; ", missingLabels);
    return note.length() > NOTE_LIMIT ? note.substring(0, NOTE_LIMIT) : note;
  }

  /** Teslim ve sonrası (fatura, kapanış): harcırah önerisi onaylanabilir. */
  private static final Set<ShipmentStatus> PER_DIEM_OPEN =
      EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED);

  /**
   * Teslim kancası (P8-B3): sefer TESLİM edildikten sonra sürücü harcırahı önerilir ve onaylanır.
   * Teslim hangi yoldan gelirse gelsin (ofis durum ucu, sürücü uygulaması) öneri bu durumlardan
   * anlık hesaplanır; teslim öncesi onay 409 {@code PER_DIEM_NOT_DELIVERED}.
   */
  public static boolean perDiemOpen(ShipmentStatus status) {
    return PER_DIEM_OPEN.contains(status);
  }

  /** PLANNED (ve teklif) tam; yüklenmiş/yoldaki kısıtlı; teslim ve sonrası yalnız not. */
  public static EditLevel editLevel(ShipmentStatus status) {
    return EDIT_LEVELS.getOrDefault(status, EditLevel.NOTES_ONLY);
  }

  private static BusinessException postedCost(Facts facts) {
    return facts.subcontractCostPosted()
        ? new BusinessException(
            HttpStatus.CONFLICT,
            "COST_POSTED",
            "Bu sefere ait cariye işlenmiş taşeron gideri var; iptalden önce ters kaydını yapın.")
        : null;
  }

  private static BusinessException check(Guard guard, Facts facts) {
    return switch (guard) {
      case LEGS_ASSIGNED ->
          facts.legsAssigned()
              ? null
              : new BusinessException(
                  HttpStatus.CONFLICT,
                  "LEGS_NOT_ASSIGNED",
                  "Tüm etaplara araç veya taşeron atanmalıdır.");
      case POD ->
          facts.podRecorded()
              ? null
              : new BusinessException(
                  HttpStatus.CONFLICT,
                  "POD_REQUIRED",
                  "Teslim için önce teslim kanıtı girilmelidir.");
      // Cariye işlenmiş taşeron gideri olan sefer iptal edilemez; önce ters kayıt (12.7 Rev 1 F2).
      case NO_POSTED_COST -> postedCost(facts);
      // Yolda gerçekleşmiş borç (veresiye yakıt, sınır ücreti, taşeron) yalnız kapanışta cariye
      // yazılır; iptal edilen sefer kapanmaz. Kullanıcı gideri silmeli ya da seferi tamamlamalı.
      case NO_COST_ON_ROAD -> {
        BusinessException posted = postedCost(facts);
        if (posted != null || !facts.openAccountCosts()) {
          yield posted;
        }
        yield new BusinessException(
            HttpStatus.CONFLICT,
            "OPEN_COSTS_EXIST",
            "Bu seferde cariye bağlı, henüz işlenmemiş gider var (yakıt, geçiş, taşeron…);"
                + " iptalden önce giderleri silin ya da seferi teslim edip kapatın.");
      }
      case NONE -> null;
    };
  }
}
