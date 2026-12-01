package org.ece.blackrose.fleet.asset;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignmentResponse;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.organization.TaxIdType;
import org.junit.jupiter.api.Test;

class AssetAssignmentPdfTest {

  private static final CompanyIdentity COMPANY =
      new CompanyIdentity(
          UUID.randomUUID(),
          "Örnek Nakliyat A.Ş.",
          "Örnek",
          TaxIdType.VKN,
          "1234567890",
          "Kadıköy",
          null,
          "Moda Cad. 1",
          "İstanbul",
          "Kadıköy",
          null,
          null,
          null,
          null);

  @Test
  void herDurumIcinPdfUretilir() {
    for (AssignmentStatus status : AssignmentStatus.values()) {
      byte[] pdf = AssetAssignmentPdf.render(response(status, status.writesOff()), COMPANY);
      assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
      assertThat(pdf.length).isGreaterThan(500);
    }
  }

  @Test
  void kesintiYokkenVeBosAlanlardaDaUretilir() {
    AssignmentResponse bare =
        new AssignmentResponse(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "Tüp",
            null,
            null,
            1,
            null,
            null,
            null,
            null,
            LocalDate.of(2026, 11, 1),
            " ",
            AssignmentStatus.RETURNED,
            null,
            null,
            null,
            false,
            null,
            UUID.randomUUID(),
            UUID.randomUUID(),
            List.of());
    assertThat(AssetAssignmentPdf.render(bare, COMPANY)).isNotEmpty();
  }

  @Test
  void baslikDurumaGore() {
    assertThat(AssetAssignmentPdf.title(AssignmentStatus.ACTIVE)).isEqualTo("Zimmet Tutanağı");
    assertThat(AssetAssignmentPdf.title(AssignmentStatus.RETURNED)).contains("Devir");
    assertThat(AssetAssignmentPdf.title(AssignmentStatus.LOST)).contains("Kayıp");
    assertThat(AssetAssignmentPdf.title(AssignmentStatus.SCRAPPED)).contains("Hurda");
  }

  private static AssignmentResponse response(AssignmentStatus status, boolean deduction) {
    boolean closed = status != AssignmentStatus.ACTIVE;
    return new AssignmentResponse(
        UUID.randomUUID(),
        UUID.randomUUID(),
        "Takograf kartı",
        "Ekipman",
        "TK-9",
        1,
        UUID.randomUUID(),
        "34AB01",
        UUID.randomUUID(),
        "Ali Yılmaz",
        LocalDate.of(2026, 11, 1),
        "Teslim edildi",
        status,
        closed ? LocalDate.of(2026, 11, 20) : null,
        closed ? "Kapanış notu" : null,
        deduction ? Money.of("1250.50", "TRY") : null,
        deduction,
        null,
        UUID.randomUUID(),
        UUID.randomUUID(),
        List.of());
  }
}
