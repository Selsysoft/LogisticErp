package org.ece.blackrose.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class PersonalDataRekeyRunnerTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final PersonalDataProtector protector = mock(PersonalDataProtector.class);
  private final TenantRepository tenants = mock(TenantRepository.class);
  private final PersonalDataRekeyRunner runner =
      new PersonalDataRekeyRunner(jdbc, protector, tenants);

  @BeforeEach
  void prefix() {
    when(protector.currentPrefix()).thenReturn("pii:00000000:");
    when(protector.rekey("eski")).thenReturn("pii:00000000:yeni");
  }

  @Test
  void gecersizSemaAdiReddedilir() {
    assertThatThrownBy(() -> runner.rekey("Bozuk\"; drop"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> runner.rekey(null)).isInstanceOf(IllegalArgumentException.class);
    verify(jdbc, never()).queryForList(anyString(), anyString(), any());
  }

  @Test
  void kiracininHatasiDigerleriniDurdurmazVeMinusBirDoner() {
    Tenant broken = tenant("t_bozuk");
    Tenant fine = tenant("t_saglam");
    when(tenants.findByStatus(TenantStatus.ACTIVE)).thenReturn(List.of(broken));
    when(tenants.findByStatus(TenantStatus.SUSPENDED)).thenReturn(List.of(fine));
    when(jdbc.queryForList(contains("\"t_bozuk\""), anyString(), any()))
        .thenThrow(new IllegalStateException("bozuk"));
    when(jdbc.queryForList(contains("\"t_saglam\""), anyString(), any())).thenReturn(List.of());

    assertThat(runner.rekeyQuietly("t_bozuk")).isEqualTo(-1);
    assertThat(runner.rekeyAll()).isZero();
    runner.onApplicationReady();
    verify(tenants, org.mockito.Mockito.times(2)).findByStatus(TenantStatus.SUSPENDED);
  }

  @Test
  void eskiSatirlarYenidenSifrelenirVeToplamDoner() {
    Tenant tenant = tenant("t_a");
    when(tenants.findByStatus(TenantStatus.ACTIVE)).thenReturn(List.of(tenant));
    when(tenants.findByStatus(TenantStatus.SUSPENDED)).thenReturn(List.of());
    // account.address_enc: bir eski satır, sonra boş; diğer kolonlar boş.
    when(jdbc.queryForList(contains("\"t_a\""), anyString(), any()))
        .thenAnswer(
            inv ->
                ((String) inv.getArgument(0)).contains("address_enc as v from \"t_a\".account ")
                    ? List.of(Map.of("id", UUID.randomUUID(), "v", "eski"))
                    : List.of());
    when(jdbc.batchUpdate(anyString(), anyList())).thenReturn(new int[] {1});

    // Parti BATCH'ten küçük: tek sorguda biter.
    assertThat(runner.rekeyAll()).isEqualTo(1);
  }

  @Test
  void bozukSatirAtlanirDigerleriTasinirVeSiraIdIleIlerler() {
    UUID bad = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID good = UUID.fromString("00000000-0000-0000-0000-000000000002");
    when(protector.rekey("bozuk")).thenThrow(new IllegalStateException("tanınmayan anahtar"));
    List<Map<String, Object>> page = new ArrayList<>();
    for (int i = 0; i < PersonalDataRekeyRunner.BATCH - 2; i++) {
      page.add(Map.of("id", new UUID(1, i), "v", "eski"));
    }
    page.add(0, Map.of("id", bad, "v", "bozuk"));
    page.add(1, Map.of("id", good, "v", "eski"));
    List<Object> cursors = new ArrayList<>();
    when(jdbc.queryForList(anyString(), anyString(), any()))
        .thenAnswer(
            inv -> {
              if (!((String) inv.getArgument(0))
                  .contains("national_id_enc as v from \"t_a\".personnel ")) {
                return List.of();
              }
              cursors.add(inv.getArgument(2));
              // İlk parti dolu (BATCH), ikinci parti boş: imleç son kimliğe ilerlemeli.
              return cursors.size() == 1 ? page : List.of();
            });
    when(jdbc.batchUpdate(anyString(), anyList()))
        .thenAnswer(inv -> new int[((List<?>) inv.getArgument(1)).size()]);

    runner.rekey("t_a");

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<Object[]>> args = ArgumentCaptor.forClass(List.class);
    verify(jdbc).batchUpdate(contains("t_a\".personnel set national_id_enc"), args.capture());
    assertThat(args.getValue()).hasSize(PersonalDataRekeyRunner.BATCH - 1);
    assertThat(args.getValue()).noneMatch(row -> bad.equals(row[1]));
    assertThat(cursors).hasSize(2);
    assertThat(cursors.get(0)).isEqualTo(new UUID(0, 0));
    assertThat(cursors.get(1)).isEqualTo(page.get(page.size() - 1).get("id"));
  }

  /** Göçlerdeki her şifreli kişisel veri kolonu yeniden şifreleme listesinde olmalı. */
  @Test
  void gocdekiTumSifreliKolonlarListede() throws IOException {
    Set<String> expected = new HashSet<>();
    Pattern table =
        Pattern.compile("(?i)(?:create|alter)\\s+table\\s+(?:if\\s+(?:not\\s+)?exists\\s+)?(\\w+)");
    Pattern column =
        Pattern.compile("(?i)^\\s*(?:add\\s+column\\s+)?(\\w+_enc)\\s+(?:text|varchar)");
    try (Stream<Path> files = Files.list(Path.of("src/main/resources/db/migration/tenant"))) {
      for (Path file : files.sorted().toList()) {
        String current = null;
        for (String line : Files.readAllLines(file)) {
          Matcher t = table.matcher(line);
          if (t.find()) {
            current = t.group(1).toLowerCase(Locale.ROOT);
          }
          Matcher c = column.matcher(line);
          if (c.find() && current != null && !"password_enc".equalsIgnoreCase(c.group(1))) {
            expected.add(current + "." + c.group(1).toLowerCase(Locale.ROOT));
          }
        }
      }
    }
    Set<String> listed = new HashSet<>();
    PersonalDataRekeyRunner.COLUMNS.forEach(col -> listed.add(col[0] + "." + col[1]));
    assertThat(expected).contains("personnel.iban_enc", "driver.address_enc");
    assertThat(listed).containsExactlyInAnyOrderElementsOf(expected);
  }

  private static Tenant tenant(String schema) {
    Tenant tenant = mock(Tenant.class);
    when(tenant.getSchemaName()).thenReturn(schema);
    when(tenant.getCode()).thenReturn(schema);
    return tenant;
  }
}
