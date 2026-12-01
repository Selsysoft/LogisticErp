package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.ece.blackrose.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tenant V92 (P3 Paket 16 K6, DA 1.33): teslim kanıtına teslim miktarı/hasar sütunları ve negatif
 * değer kısıtı; hasar fotoğrafı hazır dosya türü. Firma aynı adlı türü kendisi açtıysa göç hatasız
 * geçer ve ikinci tür eklenmez.
 */
class DeliveryIssueMigrationIT extends AbstractIntegrationTest {

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  @Test
  void emptySchemaGetsColumnsCheckAndDamagePhotoType() {
    String schema = newSchema();
    flyway(schema, "92").migrate();

    List<Map<String, Object>> columns =
        jdbc.queryForList(
            "select column_name, is_nullable, column_default from information_schema.columns"
                + " where table_schema = ? and table_name = 'proof_of_delivery' and column_name in"
                + " ('delivered_quantity', 'missing_quantity', 'delivered_weight_kg', 'damaged',"
                + " 'damage_note') order by column_name",
            schema);
    assertThat(columns).hasSize(5);
    Map<String, Object> damaged =
        columns.stream()
            .filter(c -> "damaged".equals(c.get("column_name")))
            .findFirst()
            .orElseThrow();
    assertThat(damaged.get("is_nullable")).isEqualTo("NO");
    assertThat(String.valueOf(damaged.get("column_default"))).isEqualTo("false");
    assertThat(
            jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname ="
                    + " 'proof_of_delivery_quantities_ck' and connamespace = ?::regnamespace",
                String.class,
                schema))
        .contains("missing_quantity")
        .contains("delivered_weight_kg");
    Map<String, Object> type =
        jdbc.queryForMap(
            "select name, builtin, active from \"%s\".shipment_document_type where code ="
                    .formatted(schema)
                + " 'DAMAGE_PHOTO'");
    assertThat(type)
        .containsEntry("name", "Hasar fotoğrafı")
        .containsEntry("builtin", true)
        .containsEntry("active", true);
    assertThat(flyway(schema, "92").migrate().migrationsExecuted).isZero();
  }

  @Test
  void companyOwnSameNamedTypeIsKeptAndNoDuplicateIsAdded() {
    String schema = newSchema();
    flyway(schema, "91").migrate();
    jdbc.update(
        ("insert into \"%s\".shipment_document_type (id, code, name, builtin, created_by,"
                + " created_at, updated_by, updated_at) values (gen_random_uuid(), 'HASAR',"
                + " 'hasar fotoğrafı', false, 'u', now(), 'u', now())")
            .formatted(schema));

    flyway(schema, "92").migrate();

    assertThat(
            jdbc.queryForList(
                "select code from \"%s\".shipment_document_type where lower(name) like 'hasar%%'"
                    .formatted(schema),
                String.class))
        .containsExactly("HASAR");
  }

  private static String newSchema() {
    return "pdmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
  }

  private Flyway flyway(String schema, String target) {
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .locations("classpath:db/migration/tenant")
        .target(target)
        .load();
  }
}
