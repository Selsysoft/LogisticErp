package org.ece.blackrose.personnel.employment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** İstihdam dönemi uçlarının istek ve yanıtları (P11-B3). */
public final class EmploymentDtos {

  private EmploymentDtos() {}

  /**
   * Dönem girişi/güncellemesi. Şirket iş yerinden türetilir; {@code endDate} boş = devam ediyor;
   * {@code exitReason} yalnız bitişli dönemde.
   */
  @Schema(name = "PersonnelEmploymentRequest")
  public record EmploymentRequest(
      @NotNull UUID branchId,
      @Size(max = 100) String department,
      @NotNull LocalDate startDate,
      LocalDate endDate,
      @Size(max = 200) String exitReason) {}

  @Schema(name = "PersonnelEmploymentResponse")
  public record EmploymentResponse(
      UUID id,
      UUID personnelId,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      String department,
      LocalDate startDate,
      LocalDate endDate,
      String exitReason) {}
}
