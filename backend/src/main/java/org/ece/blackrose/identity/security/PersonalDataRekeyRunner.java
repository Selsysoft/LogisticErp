package org.ece.blackrose.identity.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Kişisel veri şifreli alanlarını ({@code *_enc}) güncel {@code PII_ENCRYPTION_KEY}'e taşır
 * (P5-B3). Kaynak: P5-B3 öncesi 2FA anahtarıyla yazılmış öneksiz metinler ve anahtar döndürmede
 * {@code PII_ENCRYPTION_KEY_PREVIOUS} ile yazılmış metinler. Hangi anahtarla şifrelendiği önekten
 * anlaşılır ({@link PersonalDataProtector#currentPrefix()}); güncel önekli satır seçilmez, bu
 * yüzden idempotenttir ve ikinci koşu bir şey değiştirmez.
 *
 * <p>Açılışta, {@code TenantMigrationRunner} şemaları güncelledikten sonra ({@link
 * ApplicationReadyEvent} tüm {@code ApplicationRunner}'lardan sonra gelir) etkin ve askıdaki
 * kiracılarda çalışır. Hata kiracıyı kapatmaz: loglanır, sonraki açılışta yeniden denenir. Hash
 * kolonlarına dokunulmaz.
 */
@Component
public class PersonalDataRekeyRunner {

  private static final Logger log = LoggerFactory.getLogger(PersonalDataRekeyRunner.class);
  private static final Pattern SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");
  static final int BATCH = 500;

  /** {@link PersonalDataProtector} ile yazılan tüm kolonlar (tablo, kolon); sabit beyaz liste. */
  static final List<String[]> COLUMNS =
      List.of(
          new String[] {"account", "address_enc"},
          new String[] {"account", "tax_number_enc"},
          new String[] {"account_bank_account", "account_number_enc"},
          new String[] {"account_bank_account", "iban_enc"},
          new String[] {"fund_account", "account_no_enc"},
          new String[] {"driver", "national_id_enc"},
          new String[] {"driver", "address_enc"},
          new String[] {"personnel", "national_id_enc"},
          new String[] {"personnel", "iban_enc"},
          new String[] {"personnel", "address_enc"},
          // P6-B5: ödeme talimatındaki alıcı IBAN'ı.
          new String[] {"payment_evidence", "instruction_iban_enc"});

  private final JdbcTemplate jdbc;
  private final PersonalDataProtector protector;
  private final TenantRepository tenants;

  public PersonalDataRekeyRunner(
      JdbcTemplate jdbc, PersonalDataProtector protector, TenantRepository tenants) {
    this.jdbc = jdbc;
    this.protector = protector;
    this.tenants = tenants;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    rekeyAll();
  }

  /** Etkin ve askıdaki kiracıları dolaşır; yeniden şifrelenen alan sayısını döner. */
  public int rekeyAll() {
    int total = 0;
    for (TenantStatus status : List.of(TenantStatus.ACTIVE, TenantStatus.SUSPENDED)) {
      for (Tenant tenant : tenants.findByStatus(status)) {
        total += Math.max(rekeyQuietly(tenant.getSchemaName()), 0);
      }
    }
    if (total > 0) {
      log.info("Kişisel veri yeniden şifreleme tamamlandı: {} alan", total);
    }
    return total;
  }

  /**
   * @return yeniden şifrelenen alan sayısı; hata olursa -1
   */
  public int rekeyQuietly(String schema) {
    try {
      return rekey(schema);
    } catch (RuntimeException ex) {
      // Ayrıntıda şifreli/düz değer yok; yalnız şema ve hata türü.
      log.error(
          "Kişisel veri yeniden şifreleme başarısız: {} ({})", schema, ex.getClass().getName());
      return -1;
    }
  }

  /** Şemadaki tüm kişisel veri kolonlarını 500'lük partilerle taşır. */
  public int rekey(String schema) {
    if (schema == null || !SCHEMA.matcher(schema).matches()) {
      throw new IllegalArgumentException("Geçersiz şema adı.");
    }
    int total = 0;
    for (String[] column : COLUMNS) {
      total += rekey(schema, column[0], column[1]);
    }
    if (total > 0) {
      log.info("Kişisel veri yeniden şifreleme: {} alan ({})", total, schema);
    }
    return total;
  }

  /**
   * Kimlik sırasıyla ({@code id > son}) ilerler: çözülemeyen satır (bozuk hex, bilinmeyen anahtar)
   * tablo, kolon ve kimliğiyle (değer olmadan) loglanıp atlanır; kiracının kalan satırları ve
   * kolonları taşınmaya devam eder.
   */
  private int rekey(String schema, String table, String column) {
    String select =
        ("select id, %2$s as v from \"%1$s\".%3$s where %2$s is not null and %2$s not like ?"
                    + " and id > ?")
                .formatted(schema, column, table)
            + " order by id limit "
            + BATCH;
    String update =
        "update \"%1$s\".%3$s set %2$s = ? where id = ? and %2$s = ?"
            .formatted(schema, column, table);
    String current = protector.currentPrefix() + "%";
    UUID last = new UUID(0, 0);
    int total = 0;
    while (true) {
      List<Map<String, Object>> rows = jdbc.queryForList(select, current, last);
      List<Object[]> args = new ArrayList<>();
      for (Map<String, Object> row : rows) {
        UUID id = (UUID) row.get("id");
        String old = (String) row.get("v");
        last = id;
        try {
          args.add(new Object[] {protector.rekey(old), id, old});
        } catch (RuntimeException ex) {
          log.error(
              "Kişisel veri yeniden şifrelenemedi: {}.{}.{} id={} ({})",
              schema,
              table,
              column,
              id,
              ex.getClass().getName());
        }
      }
      if (!args.isEmpty()) {
        for (int count : jdbc.batchUpdate(update, args)) {
          total += Math.max(count, 0);
        }
      }
      if (rows.size() < BATCH) {
        return total;
      }
    }
  }
}
