package org.ece.blackrose.reporting.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** P8-B8 · R.63 belge takvimi: araç ve sürücü belgelerinin bitiş tarihleri. */
public final class DocumentCalendarDtos {

  private DocumentCalendarDtos() {}

  /** Belgenin sahibi. */
  @Schema(name = "DocumentCalendarSubject")
  public enum Subject {
    VEHICLE,
    DRIVER
  }

  /** Bitiş tarihine göre durum: geçmiş, uyarı süresi içinde ya da geçerli. */
  @Schema(name = "DocumentCalendarStatus")
  public enum Status {
    EXPIRED,
    DUE_SOON,
    VALID
  }

  /** Bir araç/sürücü ve belge türünün güncel (en geç bitişli) belgesi. */
  @Schema(name = "DocumentCalendarRowResponse")
  public record DocumentCalendarRowResponse(
      Subject subjectType,
      UUID subjectId,
      String subjectLabel,
      String docType,
      String docTypeName,
      String number,
      LocalDate expiresOn,
      int daysLeft,
      Status status) {}

  /** Takvim: satırlar bitiş tarihine göre; sayaçlar listelenen satırlar içindir. */
  @Schema(name = "DocumentCalendarResponse")
  public record DocumentCalendarResponse(
      LocalDate from,
      LocalDate to,
      int total,
      int expired,
      int dueSoon,
      List<DocumentCalendarRowResponse> rows,
      List<DocumentCalendarEmptySubjectResponse> emptySubjects,
      /**
       * Listelenen araçlardan dorse olanlar (Paket 15 K3): dorsenin zorunlu belge kümesi ayrıdır.
       */
      List<UUID> trailerIds) {}

  /** Takvimde hiç satırı olmayan araç/sürücü ({@code includeEmpty=true}); boşsa hiçbiri. */
  @Schema(name = "DocumentCalendarEmptySubjectResponse")
  public record DocumentCalendarEmptySubjectResponse(
      Subject subjectType, UUID subjectId, String label) {}
}
