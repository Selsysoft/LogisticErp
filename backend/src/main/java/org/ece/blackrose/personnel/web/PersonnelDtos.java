package org.ece.blackrose.personnel.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;

/** Personel kartı uçlarının istek ve yanıtları (P5-B4). Maaş alanı yok (DA-9). */
public final class PersonnelDtos {

  private PersonnelDtos() {}

  /**
   * Yeni kart. Şirket iş yerinden türetilir. {@code driverId} verilirse kart sürücünün carisini
   * kullanır (sürücünün şirketiyle aynı şirket olmalı); verilmezse yeni personel carisi açılır.
   * T.C. no, IBAN ve adres boşsa yazılmaz.
   */
  @Schema(name = "PersonnelCreateRequest")
  public record CreatePersonnelRequest(
      @NotBlank @Size(max = 200) String fullName,
      @Size(max = 100) String position,
      @NotNull UUID branchId,
      LocalDate hireDate,
      @Size(max = 20) String nationalId,
      @Size(max = 42) String iban,
      @Size(max = 500) String address,
      UUID userId,
      UUID driverId) {}

  /**
   * Kart güncelleme. Şirket değişmez (başka şirketin iş yeri 422). {@code nationalId}/{@code
   * iban}/{@code address}: null = değişmez, boş = silinir.
   */
  @Schema(name = "PersonnelUpdateRequest")
  public record UpdatePersonnelRequest(
      @NotBlank @Size(max = 200) String fullName,
      @Size(max = 100) String position,
      @NotNull UUID branchId,
      LocalDate hireDate,
      LocalDate exitDate,
      @NotNull PersonnelStatus status,
      @Size(max = 20) String nationalId,
      @Size(max = 42) String iban,
      @Size(max = 500) String address,
      UUID userId) {}

  /** Liste ve detay satırı; kişisel veri yalnız maskeli. */
  @Schema(name = "PersonnelResponse")
  public record PersonnelResponse(
      UUID id,
      String fullName,
      String position,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      LocalDate hireDate,
      LocalDate exitDate,
      PersonnelStatus status,
      String nationalIdMasked,
      String ibanMasked,
      boolean hasAddress,
      UUID userId,
      UUID driverId,
      boolean driver,
      UUID accountId,
      // P5-B5: etkin kurallara göre eksikler (kod + ciddiyet).
      List<MissingItem> missing) {}

  /** Düz T.C. no, IBAN ve adres; yalnız düzenleme izniyle, denetim olayıyla. */
  @Schema(name = "PersonnelPersonalDataResponse")
  public record PersonnelPersonalDataResponse(
      UUID id, String nationalId, String iban, String address) {}

  /** Sürücülerden üretim sonucu: açılan, zaten olan ve çakışma nedeniyle atlanan sürücüler. */
  @Schema(name = "PersonnelFromDriversResponse")
  public record FromDriversResponse(int created, int existing, List<String> skippedDriverCodes) {}

  @Schema(name = "PersonnelFacet")
  public record PersonnelFacet(String field, List<PersonnelFacetValue> values, boolean truncated) {}

  @Schema(name = "PersonnelFacetValue")
  public record PersonnelFacetValue(String value, String label, long count) {}
}
