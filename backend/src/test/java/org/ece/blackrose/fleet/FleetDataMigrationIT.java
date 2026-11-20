package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.ece.blackrose.finance.AccountTestSupport;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.OdometerSource;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.domain.TractorTrailerAssignment;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TrackingProviderRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleOdometerReadingRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.service.TenantMigrator;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * DA-2 göçleri (tenant V42–V47) boş ve dolu şemada hatasız çalışır. V46: iş yerisiz sürücü en eski
 * etkin iş yerine atanır; hiç iş yeri olmayan kiracıda sürücü varsa varsayılan iş yeri açılır,
 * sürücü yoksa iş yeri açılmaz; her durumda {@code driver.branch_id} NOT NULL olur. Kısıtlar
 * veritabanında korunur; yeni varlık alanları ve depo sorguları şemayla uyumludur.
 */
class FleetDataMigrationIT extends AccountTestSupport {

  private static final LocalDate DATE = LocalDate.of(2026, 3, 10);
  private static final OffsetDateTime TIME =
      OffsetDateTime.of(2026, 3, 10, 9, 0, 0, 0, ZoneOffset.UTC);

  private static final String CHECK_VIOLATION = "23514";
  private static final String UNIQUE_VIOLATION = "23505";
  private static final String NOT_NULL_VIOLATION = "23502";

  private static final List<String> NEW_VERSIONS = List.of("42", "43", "44", "45", "46", "47");

  private static final List<String> TABLES =
      List.of(
          "vehicle_driver_assignment",
          "tractor_trailer_assignment",
          "vehicle_odometer_reading",
          "tracking_provider",
          "personnel_document_type",
          "driver_document");

  private static final List<String> INDEXES =
      List.of(
          "vehicle_driver_assignment_current_uq",
          "tractor_trailer_assignment_tractor_current_uq",
          "tractor_trailer_assignment_trailer_current_uq",
          "vehicle_odometer_reading_vehicle_idx",
          "tracking_provider_name_uq",
          "vehicle_tracking_device_uq",
          "personnel_document_type_code_uq",
          "driver_document_driver_idx",
          "driver_national_id_uq");

  @Autowired DataSource dataSource;
  @Autowired TenantMigrator migrator;
  @Autowired PlatformTransactionManager transactionManager;
  @Autowired PersonalDataProtector protector;
  @Autowired VehicleRepository vehicles;
  @Autowired DriverRepository drivers;
  @Autowired VehicleDriverAssignmentRepository driverAssignments;
  @Autowired TractorTrailerAssignmentRepository trailerAssignments;
  @Autowired VehicleOdometerReadingRepository odometerReadings;
  @Autowired TrackingProviderRepository trackingProviders;
  @Autowired PersonnelDocumentTypeRepository documentTypes;
  @Autowired DriverDocumentRepository driverDocuments;
  @Autowired ShipmentLegRepository legs;

  // Boş kiracı: V1'den V47'ye; iş yeri de sürücü de yok.
  @Test
  void bosSemadaGocGecerIsYeriAcilmazVeKisitKonur() {
    String s = newSchema();
    migrator.migrate(s);

    assertThat(versions(s)).containsAll(NEW_VERSIONS);
    assertThat(count(s, "branch")).isZero();
    assertThat(branchIdNullable(s)).isEqualTo("NO");
    assertSchemaObjects(s);
    assertThat(
            jdbc.queryForList(
                q(s, "select code from %s.personnel_document_type where not deleted"),
                String.class))
        .containsExactlyInAnyOrder(
            "TACHOGRAPH_CARD", "CRIMINAL_RECORD", "EMPLOYMENT_CONTRACT", "SGK_ENTRY");
    assertThat(flyway(s, null).migrate().migrationsExecuted).isZero();
    flyway(s, null).validate();
  }

  // Dolu kiracı: iş yerisiz sürücüler en eski etkin iş yerine; mevcut veriler değişmez.
  @Test
  void doluSemadaIsYerisizSurucuEnEskiEtkinIsYerineAtanir() {
    String s = schemaAtV41();
    UUID company = defaultCompany(s);
    branch(s, "ESKI-PASIF", company, false, false, TIME.minusYears(6));
    branch(s, "SILINMIS", company, true, true, TIME.minusYears(7));
    UUID oldest = branch(s, "ESKI", company, true, false, TIME.minusYears(5));
    UUID newer = branch(s, "YENI", company, true, false, TIME.minusYears(1));
    UUID account = account(s);
    UUID orphan = driver(s, "S1", account, null, false);
    UUID deletedOrphan = driver(s, "S2", account, null, true);
    UUID placed = driver(s, "S3", account, newer, false);
    UUID vehicle = vehicle(s, "34ABC01", newer);
    UUID leg = leg(s, account, newer, vehicle, orphan);

    migrator.migrate(s);

    assertThat(versions(s)).containsAll(NEW_VERSIONS);
    assertThat(branchOf(s, orphan)).isEqualTo(oldest);
    assertThat(branchOf(s, deletedOrphan)).isEqualTo(oldest);
    assertThat(branchOf(s, placed)).isEqualTo(newer);
    assertThat(count(s, "branch")).isEqualTo(4);
    assertThat(branchIdNullable(s)).isEqualTo("NO");
    assertThat(
            jdbc.queryForMap(
                q(
                    s,
                    "select hire_date, nationality, national_id_enc, national_id_hash,"
                        + " national_id_masked, address_enc, full_name from %s.driver where id = ?"),
                orphan))
        .containsEntry("full_name", "S1")
        .containsEntry("hire_date", null)
        .containsEntry("nationality", null)
        .containsEntry("national_id_enc", null)
        .containsEntry("national_id_hash", null)
        .containsEntry("national_id_masked", null)
        .containsEntry("address_enc", null);
    Map<String, Object> v =
        jdbc.queryForMap(
            q(
                s,
                "select plate, odometer_km, refrigerated, body_type, tracking_provider_id,"
                    + " carrier_account_id, description from %s.vehicle where id = ?"),
            vehicle);
    assertThat(v.get("plate")).isEqualTo("34ABC01");
    assertThat((BigDecimal) v.get("odometer_km")).isEqualByComparingTo("120000");
    assertThat(v.get("refrigerated")).isEqualTo(false);
    assertThat(v.get("body_type")).isNull();
    assertThat(v.get("tracking_provider_id")).isNull();
    assertThat(v.get("carrier_account_id")).isNull();
    assertThat(v.get("description")).isNull();
    Map<String, Object> l =
        jdbc.queryForMap(
            q(
                s,
                "select vehicle_id, driver_id, start_odometer, end_odometer, actual_km,"
                    + " carrier_plate, carrier_driver_name from %s.shipment_leg where id = ?"),
            leg);
    assertThat(l.get("vehicle_id")).isEqualTo(vehicle);
    assertThat(l.get("driver_id")).isEqualTo(orphan);
    assertThat(l.get("start_odometer")).isNull();
    assertThat(l.get("end_odometer")).isNull();
    assertThat(l.get("actual_km")).isNull();
    assertThat(l.get("carrier_plate")).isNull();
    assertThat(l.get("carrier_driver_name")).isNull();
    assertSchemaObjects(s);
  }

  // Sürücü var, iş yeri hiç yok: varsayılan şirkette "Merkez" iş yeri açılır.
  @Test
  void isYeriOlmayanKiracidaSurucuVarsaVarsayilanIsYeriAcilir() {
    String s = schemaAtV41();
    UUID company = defaultCompany(s);
    UUID account = account(s);
    UUID d1 = driver(s, "S1", account, null, false);
    UUID d2 = driver(s, "S2", account, null, true);

    migrator.migrate(s);

    Map<String, Object> created =
        jdbc.queryForMap(
            q(s, "select id, code, name, company_id, active, deleted, created_by from %s.branch"));
    assertThat(created)
        .containsEntry("code", "IY-0001")
        .containsEntry("name", "Merkez")
        .containsEntry("company_id", company)
        .containsEntry("active", true)
        .containsEntry("deleted", false)
        .containsEntry("created_by", "system");
    assertThat(branchOf(s, d1)).isEqualTo(created.get("id"));
    assertThat(branchOf(s, d2)).isEqualTo(created.get("id"));
    assertThat(branchIdNullable(s)).isEqualTo("NO");
  }

  // Yalnız silinmiş iş yeri var: yeni kod silinmişlerin otomatik kodundan devam eder.
  @Test
  void yalnizSilinmisIsYeriVarsaYeniIsYeriSonrakiOtomatikKoduAlir() {
    String s = schemaAtV41();
    UUID company = defaultCompany(s);
    UUID gone = branch(s, "IY-0007", company, true, true, TIME.minusYears(2));
    UUID d = driver(s, "S1", account(s), null, false);

    migrator.migrate(s);

    UUID assigned = branchOf(s, d);
    assertThat(assigned).isNotEqualTo(gone);
    assertThat(
            jdbc.queryForObject(
                q(s, "select code from %s.branch where id = ?"), String.class, assigned))
        .isEqualTo("IY-0008");
    assertThat(count(s, "branch")).isEqualTo(2);
  }

  // Yalnız pasif iş yeri var: yeni iş yeri açılmaz, pasif iş yerine atanır.
  @Test
  void yalnizPasifIsYeriVarsaOnaAtanir() {
    String s = schemaAtV41();
    UUID passive = branch(s, "PASIF", defaultCompany(s), false, false, TIME);
    UUID d = driver(s, "S1", account(s), null, false);

    migrator.migrate(s);

    assertThat(branchOf(s, d)).isEqualTo(passive);
    assertThat(count(s, "branch")).isEqualTo(1);
  }

  // İş yeri ve sürücü yok (V41'den): iş yeri açılmaz, kısıt yine konur.
  @Test
  void isYeriVeSurucuYoksaIsYeriAcilmaz() {
    String s = schemaAtV41();

    migrator.migrate(s);

    assertThat(count(s, "branch")).isZero();
    assertThat(branchIdNullable(s)).isEqualTo("NO");
  }

  @Test
  void kisitlarVeritabanindaKorunur() {
    String s = schemaAtV41();
    UUID company = defaultCompany(s);
    UUID b = branch(s, "B1", company, true, false, TIME);
    UUID account = account(s);
    UUID d1 = driver(s, "S1", account, b, false);
    UUID d2 = driver(s, "S2", account, b, false);
    UUID tractor = vehicle(s, "34TIR01", b);
    UUID tractor2 = vehicle(s, "34TIR02", b);
    UUID trailer = vehicle(s, "34DOR01", b);
    migrator.migrate(s);

    // Sürücü iş yerisiz eklenemez.
    rejected(
        NOT_NULL_VIOLATION,
        "branch_id",
        () -> insert(s, "driver", driverValues("S9", account, null, false)));

    // Araç–sürücü: aralık ve tek güncel kayıt.
    insert(s, "vehicle_driver_assignment", assignment(tractor, d1, DATE, null));
    rejected(
        CHECK_VIOLATION,
        "vehicle_driver_assignment_range_ck",
        () ->
            insert(
                s, "vehicle_driver_assignment", assignment(tractor2, d2, DATE, DATE.minusDays(1))));
    rejected(
        UNIQUE_VIOLATION,
        "vehicle_driver_assignment_current_uq",
        () -> insert(s, "vehicle_driver_assignment", assignment(tractor, d2, DATE, null)));
    // Kapanmış kayıt ve silinmiş güncel kayıt tekilliği bozmaz.
    inRolledBackTransaction(
        () -> {
          insert(
              s,
              "vehicle_driver_assignment",
              assignment(tractor, d2, DATE.minusDays(30), DATE.minusDays(1)));
          Map<String, Object> deleted = assignment(tractor, d2, DATE, null);
          deleted.put("deleted", true);
          insert(s, "vehicle_driver_assignment", deleted);
        });

    // Çekici–dorse.
    rejected(
        CHECK_VIOLATION,
        "tractor_trailer_assignment_distinct_ck",
        () -> insert(s, "tractor_trailer_assignment", trailerAssignment(tractor, tractor)));
    insert(s, "tractor_trailer_assignment", trailerAssignment(tractor, trailer));
    rejected(
        UNIQUE_VIOLATION,
        "tractor_trailer_assignment_trailer_current_uq",
        () -> insert(s, "tractor_trailer_assignment", trailerAssignment(tractor2, trailer)));
    rejected(
        UNIQUE_VIOLATION,
        "tractor_trailer_assignment_tractor_current_uq",
        () -> insert(s, "tractor_trailer_assignment", trailerAssignment(tractor, tractor2)));

    // Km.
    rejected(
        CHECK_VIOLATION,
        "vehicle_odometer_reading_km_ck",
        () -> insert(s, "vehicle_odometer_reading", reading(tractor, "-1", "MANUAL")));
    rejected(
        CHECK_VIOLATION,
        "vehicle_odometer_reading_source_ck",
        () -> insert(s, "vehicle_odometer_reading", reading(tractor, "10", "GPS")));
    UUID leg = leg(s, account, b, tractor, d1);
    rejected(
        CHECK_VIOLATION,
        "shipment_leg_odometer_ck",
        () ->
            jdbc.update(
                q(
                    s,
                    "update %s.shipment_leg set start_odometer = 500, end_odometer = 400"
                        + " where id = ?"),
                leg));
    jdbc.update(
        q(
            s,
            "update %s.shipment_leg set start_odometer = 400, end_odometer = 500, actual_km = 100,"
                + " carrier_plate = '06XYZ99' where id = ?"),
        leg);

    // Takip cihazı ve kasa tipi.
    UUID provider = insert(s, "tracking_provider", Map.of("name", "Arvento"));
    rejected(
        UNIQUE_VIOLATION,
        "tracking_provider_name_uq",
        () -> insert(s, "tracking_provider", Map.of("name", "ARVENTO")));
    jdbc.update(
        q(
            s,
            "update %s.vehicle set tracking_provider_id = ?, tracking_device_serial = 'SN-1'"
                + " where id = ?"),
        provider,
        tractor);
    rejected(
        UNIQUE_VIOLATION,
        "vehicle_tracking_device_uq",
        () ->
            jdbc.update(
                q(
                    s,
                    "update %s.vehicle set tracking_provider_id = ?,"
                        + " tracking_device_serial = 'SN-1' where id = ?"),
                provider,
                tractor2));
    rejected(
        CHECK_VIOLATION,
        "vehicle_body_type_ck",
        () -> jdbc.update(q(s, "update %s.vehicle set body_type = 'UFO' where id = ?"), tractor));

    // Belge tipi ve sürücü belgesi.
    rejected(
        CHECK_VIOLATION,
        "personnel_document_type_warning_ck",
        () ->
            insert(
                s,
                "personnel_document_type",
                Map.of("code", "X1", "name", "Deneme", "warning_days", -1)));
    rejected(
        UNIQUE_VIOLATION,
        "personnel_document_type_code_uq",
        () ->
            insert(s, "personnel_document_type", Map.of("code", "SGK_ENTRY", "name", "Başka ad")));
    UUID type =
        jdbc.queryForObject(
            q(s, "select id from %s.personnel_document_type where code = 'TACHOGRAPH_CARD'"),
            UUID.class);
    rejected(
        CHECK_VIOLATION,
        "driver_document_dates_ck",
        () ->
            insert(
                s,
                "driver_document",
                Map.of(
                    "driver_id", d1,
                    "document_type_id", type,
                    "issued_on", DATE,
                    "expires_on", DATE.minusDays(1))));

    // Kimlik no: şifreli/hash birlikte; hash tekil.
    rejected(
        CHECK_VIOLATION,
        "driver_national_id_ck",
        () -> jdbc.update(q(s, "update %s.driver set national_id_enc = 'abc' where id = ?"), d1));
    rejected(
        CHECK_VIOLATION,
        "driver_nationality_ck",
        () -> jdbc.update(q(s, "update %s.driver set nationality = 'tr' where id = ?"), d1));
    String hash = "a".repeat(64);
    jdbc.update(
        q(
            s,
            "update %s.driver set national_id_enc = 'e1', national_id_hash = ?,"
                + " national_id_masked = '123******01' where id = ?"),
        hash,
        d1);
    rejected(
        UNIQUE_VIOLATION,
        "driver_national_id_uq",
        () ->
            jdbc.update(
                q(
                    s,
                    "update %s.driver set national_id_enc = 'e2', national_id_hash = ?,"
                        + " national_id_masked = '123******01' where id = ?"),
                hash,
                d2));
  }

  @Test
  void varlikVeDepoEslemeleriSemaylaUyumludurVeKapsamIsYerineGoreSuzer() throws Exception {
    World w = world("fleet-mig");
    UUID a1 = UUID.fromString(w.a1());
    UUID a2 = UUID.fromString(w.a2());
    UUID tractor = UUID.fromString(vehicleApi(w, "34FMG01", "TRACTOR", w.a1()));
    UUID trailer = UUID.fromString(vehicleApi(w, "34FMG02", "TRAILER", w.a1()));
    UUID driverA1 = UUID.fromString(driverApi(w, "FM1", w.a1()));
    UUID driverA2 = UUID.fromString(driverApi(w, "FM2", w.a2()));
    UUID customer =
        jdbc.queryForObject(
            q(w.schema(), "select account_id from %s.driver where id = ?"), UUID.class, driverA1);
    UUID legId = leg(w.schema(), customer, a1, tractor, driverA1);
    Map<String, UUID> ids = new HashMap<>();

    inTenant(
        w,
        () -> {
          TrackingProvider provider = trackingProviders.save(new TrackingProvider("Arvento"));
          TrackingProvider off = trackingProviders.save(new TrackingProvider("Eski Sağlayıcı"));
          off.update("Eski Sağlayıcı", false);
          ids.put("provider", provider.getId());

          Vehicle v = vehicles.findById(tractor).orElseThrow();
          v.updateDetails(
              new Vehicle.Details(
                  provider.getId(),
                  "SN-77",
                  "WDB9634031L123456",
                  "MOT-1",
                  "AB123456",
                  DATE,
                  BodyType.REFRIGERATED,
                  true,
                  "Frigo çekici",
                  customer,
                  "Hasan Usta",
                  "05321112233"));

          Driver d = drivers.findById(driverA1).orElseThrow();
          d.updatePersonalInfo(DATE.minusYears(2), "TR");
          var id = protector.taxIdentity("12345678901");
          d.changeNationalId(id.enc(), id.hash(), id.masked());
          d.changeAddress(protector.encrypt("Atatürk Cad. No:1 Kadıköy"));

          ids.put(
              "assignment",
              driverAssignments
                  .save(new VehicleDriverAssignment(tractor, driverA1, DATE.minusDays(10), "İlk"))
                  .getId());
          VehicleDriverAssignment closed =
              new VehicleDriverAssignment(tractor, driverA2, DATE.minusDays(40), null);
          closed.close(DATE.minusDays(11));
          driverAssignments.save(closed);
          ids.put(
              "trailerAssignment",
              trailerAssignments
                  .save(new TractorTrailerAssignment(tractor, trailer, DATE, null))
                  .getId());
          odometerReadings.save(
              new VehicleOdometerReading(
                  tractor, DATE, new BigDecimal("150000.5"), OdometerSource.MANUAL, null, null));
          odometerReadings.save(
              new VehicleOdometerReading(
                  tractor,
                  DATE.plusDays(1),
                  new BigDecimal("150420"),
                  OdometerSource.LEG_END,
                  legId,
                  "Etap sonu"));

          PersonnelDocumentType type =
              documentTypes.save(
                  new PersonnelDocumentType("MEDICAL", "Sağlık raporu", true, 15, false, true));
          type.update("Sağlık raporu (yıllık)", true, 20, true, true, true);
          ids.put("type", type.getId());
          ids.put(
              "document",
              driverDocuments
                  .save(
                      new DriverDocument(
                          driverA1, type.getId(), "SR-1", DATE, DATE.plusYears(1), "Not"))
                  .getId());

          ShipmentLeg leg = legs.findById(legId).orElseThrow();
          leg.recordOdometer(
              new BigDecimal("150000.5"), new BigDecimal("150420"), new BigDecimal("419.5"));
        });

    inTenant(
        w,
        () -> {
          Vehicle v = vehicles.findById(tractor).orElseThrow();
          assertThat(v.getTrackingProviderId()).isEqualTo(ids.get("provider"));
          assertThat(v.getTrackingDeviceSerial()).isEqualTo("SN-77");
          assertThat(v.getChassisNo()).isEqualTo("WDB9634031L123456");
          assertThat(v.getEngineNo()).isEqualTo("MOT-1");
          assertThat(v.getRegistrationSerial()).isEqualTo("AB123456");
          assertThat(v.getRegistrationDate()).isEqualTo(DATE);
          assertThat(v.getBodyType()).isEqualTo(BodyType.REFRIGERATED);
          assertThat(v.isRefrigerated()).isTrue();
          assertThat(v.getDescription()).isEqualTo("Frigo çekici");
          assertThat(v.getCarrierAccountId()).isEqualTo(customer);
          assertThat(v.getMarketDriverName()).isEqualTo("Hasan Usta");
          assertThat(v.getMarketDriverPhone()).isEqualTo("05321112233");

          Driver d = drivers.findById(driverA1).orElseThrow();
          assertThat(d.getHireDate()).isEqualTo(DATE.minusYears(2));
          assertThat(d.getNationality()).isEqualTo("TR");
          assertThat(d.getNationalIdMasked())
              .isEqualTo(protector.taxIdentity("12345678901").masked())
              .doesNotContain("12345678901");
          assertThat(protector.decrypt(d.getNationalIdEnc())).isEqualTo("12345678901");
          assertThat(d.getNationalIdHash()).isEqualTo(protector.hash("12345678901"));
          assertThat(protector.decrypt(d.getAddressEnc())).isEqualTo("Atatürk Cad. No:1 Kadıköy");

          assertThat(driverAssignments.findFirstByVehicleIdAndValidToIsNull(tractor))
              .hasValueSatisfying(
                  a -> {
                    assertThat(a.getId()).isEqualTo(ids.get("assignment"));
                    assertThat(a.getDriverId()).isEqualTo(driverA1);
                    assertThat(a.getNote()).isEqualTo("İlk");
                    assertThat(a.isCurrent()).isTrue();
                  });
          assertThat(driverAssignments.findFirstByDriverIdAndValidToIsNull(driverA2)).isEmpty();
          assertThat(driverAssignments.findByVehicleIdOrderByValidFromDesc(tractor))
              .extracting(VehicleDriverAssignment::getDriverId)
              .containsExactly(driverA1, driverA2);
          assertThat(driverAssignments.findByDriverIdOrderByValidFromDesc(driverA2))
              .singleElement()
              .satisfies(a -> assertThat(a.getValidTo()).isEqualTo(DATE.minusDays(11)));
          assertThat(driverAssignments.findByVehicleIdInAndValidToIsNull(List.of(tractor, trailer)))
              .hasSize(1);
          // Açık uçlu yeni aralık güncel kayıtla çakışır; kapanmış dönemin öncesi çakışmaz.
          assertThat(driverAssignments.overlappingByVehicle(tractor, DATE, null)).hasSize(1);
          assertThat(
                  driverAssignments.overlappingByVehicle(
                      tractor, DATE.minusDays(60), DATE.minusDays(41)))
              .isEmpty();
          assertThat(
                  driverAssignments.overlappingByVehicle(
                      tractor, DATE.minusDays(60), DATE.minusDays(40)))
              .hasSize(1);
          assertThat(driverAssignments.overlappingByDriver(driverA1, DATE, DATE)).hasSize(1);

          assertThat(trailerAssignments.findFirstByTractorIdAndValidToIsNull(tractor))
              .hasValueSatisfying(a -> assertThat(a.getTrailerId()).isEqualTo(trailer));
          assertThat(trailerAssignments.findFirstByTrailerIdAndValidToIsNull(trailer))
              .hasValueSatisfying(
                  a -> assertThat(a.getId()).isEqualTo(ids.get("trailerAssignment")));
          assertThat(trailerAssignments.findByTractorIdOrderByValidFromDesc(tractor)).hasSize(1);
          assertThat(trailerAssignments.findByTrailerIdOrderByValidFromDesc(trailer)).hasSize(1);
          assertThat(trailerAssignments.findByTractorIdInAndValidToIsNull(List.of(tractor)))
              .hasSize(1);
          assertThat(trailerAssignments.overlappingByTractor(tractor, DATE.plusDays(5), null))
              .hasSize(1);
          assertThat(
                  trailerAssignments.overlappingByTrailer(
                      trailer, DATE.minusDays(5), DATE.minusDays(1)))
              .isEmpty();

          assertThat(
                  odometerReadings
                      .findByVehicleIdOrderByReadingDateDescCreatedAtDesc(
                          tractor, PageRequest.of(0, 10))
                      .getContent())
              .extracting(VehicleOdometerReading::getSource)
              .containsExactly(OdometerSource.LEG_END, OdometerSource.MANUAL);
          assertThat(odometerReadings.findFirstByVehicleIdOrderByOdometerKmDesc(tractor))
              .hasValueSatisfying(
                  r -> {
                    assertThat(r.getOdometerKm()).isEqualByComparingTo("150420");
                    assertThat(r.getShipmentLegId()).isEqualTo(legId);
                    assertThat(r.getNote()).isEqualTo("Etap sonu");
                    assertThat(r.getReadingDate()).isEqualTo(DATE.plusDays(1));
                    assertThat(r.getVehicleId()).isEqualTo(tractor);
                  });

          assertThat(trackingProviders.findByEnabledTrueOrderByNameAsc())
              .extracting(TrackingProvider::getName)
              .containsExactly("Arvento");
          assertThat(trackingProviders.findAllByOrderByNameAsc()).hasSize(2);
          assertThat(trackingProviders.existsByNameIgnoreCase("ARVENTO")).isTrue();

          PersonnelDocumentType type = documentTypes.findById(ids.get("type")).orElseThrow();
          assertThat(type.getCode()).isEqualTo("MEDICAL");
          assertThat(type.getName()).isEqualTo("Sağlık raporu (yıllık)");
          assertThat(type.isHasExpiry()).isTrue();
          assertThat(type.getWarningDays()).isEqualTo(20);
          assertThat(type.isRequired()).isTrue();
          assertThat(type.isDriverOnly()).isTrue();
          assertThat(type.isActive()).isTrue();
          assertThat(documentTypes.findByCode("SGK_ENTRY"))
              .hasValueSatisfying(t -> assertThat(t.isHasExpiry()).isFalse());
          assertThat(documentTypes.findByActiveTrueOrderByNameAsc()).hasSize(5);
          assertThat(documentTypes.findAllByOrderByNameAsc()).hasSize(5);
          assertThat(documentTypes.existsByNameIgnoreCase("sağlık raporu (yıllık)")).isTrue();

          assertThat(driverDocuments.findByDriverIdOrderByCreatedAtDesc(driverA1))
              .singleElement()
              .satisfies(
                  doc -> {
                    assertThat(doc.getId()).isEqualTo(ids.get("document"));
                    assertThat(doc.getDocumentTypeId()).isEqualTo(ids.get("type"));
                    assertThat(doc.getNumber()).isEqualTo("SR-1");
                    assertThat(doc.getIssuedOn()).isEqualTo(DATE);
                    assertThat(doc.getExpiresOn()).isEqualTo(DATE.plusYears(1));
                    assertThat(doc.getNote()).isEqualTo("Not");
                    assertThat(doc.getDriverId()).isEqualTo(driverA1);
                  });
          assertThat(driverDocuments.findByDriverIdIn(List.of(driverA1, driverA2))).hasSize(1);

          ShipmentLeg leg = legs.findById(legId).orElseThrow();
          assertThat(leg.getStartOdometer()).isEqualByComparingTo("150000.5");
          assertThat(leg.getEndOdometer()).isEqualByComparingTo("150420");
          assertThat(leg.getActualKm()).isEqualByComparingTo("419.5");
          // Taşeron araç bilgisi taşeron atamasında korunur, öz filo atamasında boşalır.
          leg.describeCarrierVehicle("06XYZ99", "06DOR11", "Veli Şoför", "05330001122");
          leg.assignCarrier(customer);
        });

    inTenant(
        w,
        () -> {
          ShipmentLeg leg = legs.findById(legId).orElseThrow();
          assertThat(leg.getCarrierPlate()).isEqualTo("06XYZ99");
          assertThat(leg.getCarrierTrailerPlate()).isEqualTo("06DOR11");
          assertThat(leg.getCarrierDriverName()).isEqualTo("Veli Şoför");
          assertThat(leg.getCarrierDriverPhone()).isEqualTo("05330001122");
          leg.assignOwnFleet(tractor, trailer, driverA1);
        });

    inTenant(
        w,
        () -> {
          ShipmentLeg leg = legs.findById(legId).orElseThrow();
          assertThat(leg.getCarrierPlate()).isNull();
          assertThat(leg.getCarrierTrailerPlate()).isNull();
          assertThat(leg.getCarrierDriverName()).isNull();
          assertThat(leg.getCarrierDriverPhone()).isNull();

          // V46 sonrası her sürücünün iş yeri var: LIMITED kullanıcı yalnız kendi iş yerininkini
          // görür.
          assertThat(
                  drivers
                      .search("fm", BranchFilter.limited(null, List.of(a1)), PageRequest.of(0, 10))
                      .getContent())
              .extracting(Driver::getId)
              .containsExactly(driverA1);
          assertThat(
                  drivers
                      .search("fm", BranchFilter.limited(null, List.of(a2)), PageRequest.of(0, 10))
                      .getContent())
              .extracting(Driver::getId)
              .containsExactly(driverA2);
          assertThat(drivers.search("fm", BranchFilter.all(null), PageRequest.of(0, 10)))
              .hasSize(2);
        });
  }

  @Test
  void kimlikNoUcluTutarliVerilir() throws Exception {
    World w = world("fleet-mig-id");
    UUID d = UUID.fromString(driverApi(w, "ID1", w.a1()));
    inTenant(
        w,
        () -> {
          Driver driver = drivers.findById(d).orElseThrow();
          assertThatThrownBy(() -> driver.changeNationalId("enc", null, "m"))
              .isInstanceOf(IllegalArgumentException.class);
          assertThatThrownBy(() -> driver.changeNationalId(null, "h", null))
              .isInstanceOf(IllegalArgumentException.class);
          driver.changeNationalId(null, null, null);
          assertThat(driver.getNationalIdEnc()).isNull();
          assertThatThrownBy(
                  () -> new VehicleDriverAssignment(d, d, DATE, null).close(DATE.minusDays(1)))
              .isInstanceOf(IllegalArgumentException.class);
        });
  }

  // ---- yardımcılar ----

  private String vehicleApi(World w, String plate, String kind, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
  }

  private String driverApi(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/drivers"), body));
  }

  private UUID branch(
      String s, String code, UUID company, boolean active, boolean deleted, OffsetDateTime at) {
    Map<String, Object> values = new HashMap<>();
    values.put("code", code);
    values.put("name", code);
    values.put("company_id", company);
    values.put("active", active);
    values.put("deleted", deleted);
    values.put("created_at", at);
    return insert(s, "branch", values);
  }

  private UUID account(String s) {
    String group =
        jdbc.queryForObject(
            q(
                s,
                "select code from %s.account_group where account_type = 'EMPLOYEE'"
                    + " and type_default"),
            String.class);
    Map<String, Object> values = new HashMap<>();
    values.put("code", "PER-" + UUID.randomUUID().toString().substring(0, 8));
    values.put("name", "Personel");
    values.put("type", "EMPLOYEE");
    values.put("sub_group", group);
    return insert(s, "account", values);
  }

  private UUID driver(String s, String code, UUID account, UUID branch, boolean deleted) {
    return insert(s, "driver", driverValues(code, account, branch, deleted));
  }

  private static Map<String, Object> driverValues(
      String code, UUID account, UUID branch, boolean deleted) {
    Map<String, Object> values = new HashMap<>();
    values.put("code", code);
    values.put("full_name", code);
    values.put("status", "ACTIVE");
    values.put("account_id", account);
    values.put("branch_id", branch);
    values.put("deleted", deleted);
    return values;
  }

  private UUID vehicle(String s, String plate, UUID branch) {
    Map<String, Object> values = new HashMap<>();
    values.put("plate", plate);
    values.put("kind", "TRACTOR");
    values.put("ownership", "OWNED");
    values.put("status", "ACTIVE");
    values.put("branch_id", branch);
    values.put("odometer_km", new BigDecimal("120000"));
    return insert(s, "vehicle", values);
  }

  private UUID leg(String s, UUID account, UUID branch, UUID vehicle, UUID driver) {
    Map<String, Object> shipment = new HashMap<>();
    shipment.put("account_id", account);
    shipment.put("branch_id", branch);
    shipment.put("status", "PLANNED");
    shipment.put("number", "SF-" + UUID.randomUUID().toString().substring(0, 8));
    UUID shipmentId = insert(s, "shipment", shipment);
    Map<String, Object> leg = new HashMap<>();
    leg.put("shipment_id", shipmentId);
    leg.put("sequence_no", 1);
    leg.put("vehicle_id", vehicle);
    leg.put("driver_id", driver);
    return insert(s, "shipment_leg", leg);
  }

  private static Map<String, Object> assignment(
      UUID vehicle, UUID driver, LocalDate from, LocalDate to) {
    Map<String, Object> values = new HashMap<>();
    values.put("vehicle_id", vehicle);
    values.put("driver_id", driver);
    values.put("valid_from", from);
    values.put("valid_to", to);
    return values;
  }

  private static Map<String, Object> trailerAssignment(UUID tractor, UUID trailer) {
    Map<String, Object> values = new HashMap<>();
    values.put("tractor_id", tractor);
    values.put("trailer_id", trailer);
    values.put("valid_from", DATE);
    return values;
  }

  private static Map<String, Object> reading(UUID vehicle, String km, String source) {
    Map<String, Object> values = new HashMap<>();
    values.put("vehicle_id", vehicle);
    values.put("reading_date", DATE);
    values.put("odometer_km", new BigDecimal(km));
    values.put("source", source);
    return values;
  }

  private UUID branchOf(String s, UUID driver) {
    return jdbc.queryForObject(
        q(s, "select branch_id from %s.driver where id = ?"), UUID.class, driver);
  }

  private String branchIdNullable(String s) {
    return jdbc.queryForObject(
        """
        select is_nullable from information_schema.columns
        where table_schema = ? and table_name = 'driver' and column_name = 'branch_id'
        """,
        String.class,
        s);
  }

  private List<String> versions(String s) {
    return jdbc.queryForList(
        q(s, "select version from %s.flyway_schema_history where success"), String.class);
  }

  private void assertSchemaObjects(String s) {
    assertThat(
            jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = ?",
                String.class,
                s))
        .containsAll(TABLES);
    assertThat(
            jdbc.queryForList(
                "select indexname from pg_indexes where schemaname = ?", String.class, s))
        .containsAll(INDEXES);
    assertThat(
            jdbc.queryForList(
                """
                select table_name || '.' || column_name from information_schema.columns
                where table_schema = ? and table_name in ('vehicle', 'driver', 'shipment_leg')
                """,
                String.class,
                s))
        .contains(
            "vehicle.tracking_provider_id",
            "vehicle.tracking_device_serial",
            "vehicle.chassis_no",
            "vehicle.engine_no",
            "vehicle.registration_serial",
            "vehicle.registration_date",
            "vehicle.body_type",
            "vehicle.refrigerated",
            "vehicle.description",
            "vehicle.carrier_account_id",
            "vehicle.market_driver_name",
            "vehicle.market_driver_phone",
            "driver.hire_date",
            "driver.nationality",
            "driver.national_id_enc",
            "driver.national_id_hash",
            "driver.national_id_masked",
            "driver.address_enc",
            "shipment_leg.start_odometer",
            "shipment_leg.end_odometer",
            "shipment_leg.actual_km",
            "shipment_leg.carrier_plate",
            "shipment_leg.carrier_trailer_plate",
            "shipment_leg.carrier_driver_name",
            "shipment_leg.carrier_driver_phone")
        // Sürücü ücreti DA-9'da: bu göçlerde ücret kolonu yok.
        .noneMatch(c -> c.startsWith("driver.") && (c.contains("salary") || c.contains("wage")));
  }

  private UUID defaultCompany(String s) {
    return jdbc.queryForObject(q(s, "select id from %s.company where is_default"), UUID.class);
  }

  private void rejected(String sqlState, String constraint, Runnable work) {
    assertThatThrownBy(() -> inRolledBackTransaction(work))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(constraint)
        .satisfies(
            e -> {
              Throwable cause = ((DataIntegrityViolationException) e).getMostSpecificCause();
              assertThat(cause).isInstanceOf(SQLException.class);
              assertThat(((SQLException) cause).getSQLState()).as(constraint).isEqualTo(sqlState);
            });
  }

  private void inRolledBackTransaction(Runnable work) {
    TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    tx.executeWithoutResult(
        status -> {
          status.setRollbackOnly();
          work.run();
        });
  }

  private void inTenant(World w, Runnable work) {
    TenantContext.set(w.t(), w.schema());
    try {
      new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    } finally {
      TenantContext.clear();
    }
  }

  private static String newSchema() {
    return "fleetmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
  }

  private String schemaAtV41() {
    String schema = newSchema();
    flyway(schema, "41").migrate();
    return schema;
  }

  private Flyway flyway(String schema, String target) {
    var config =
        Flyway.configure()
            .dataSource(dataSource)
            .schemas(schema)
            .defaultSchema(schema)
            .locations("classpath:db/migration/tenant");
    if (target != null) {
      config.target(target);
    }
    return config.load();
  }

  /** {@code AccountDocumentFxMigrationIT} deseni: verilmeyen NOT NULL kolonlar sahte değer alır. */
  private UUID insert(String schema, String table, Map<String, Object> values) {
    Map<String, Object> row = new LinkedHashMap<>(values);
    row.putIfAbsent("id", UUID.randomUUID());
    List<Map<String, Object>> columns =
        jdbc.queryForList(
            """
            select column_name, data_type, character_maximum_length
            from information_schema.columns
            where table_schema = ? and table_name = ? and is_nullable = 'NO'
              and column_default is null
            order by ordinal_position
            """,
            schema,
            table);
    for (Map<String, Object> column : columns) {
      String name = (String) column.get("column_name");
      if (!row.containsKey(name)) {
        row.put(
            name,
            dummy(name, (String) column.get("data_type"), column.get("character_maximum_length")));
      }
    }
    List<String> names = new ArrayList<>(row.keySet());
    jdbc.update(
        "insert into \"%s\".%s (%s) values (%s)"
            .formatted(
                schema,
                table,
                String.join(", ", names),
                names.stream().map(n -> "?").collect(Collectors.joining(", "))),
        row.values().toArray());
    return (UUID) row.get("id");
  }

  private static Object dummy(String name, String type, Object length) {
    return switch (type) {
      case "uuid" -> UUID.randomUUID();
      case "character varying", "text" -> "X";
      case "character" ->
          name.equals("currency") ? "TRY" : "X".repeat(((Number) length).intValue());
      case "numeric", "integer", "bigint", "smallint" -> 1;
      case "boolean" -> false;
      case "date" -> DATE;
      case "timestamp with time zone" -> TIME;
      default -> throw new IllegalArgumentException(name + " için sahte değer yok: " + type);
    };
  }

  private long count(String s, String fromWhere) {
    return jdbc.queryForObject(q(s, "select count(*) from %s." + fromWhere), Long.class);
  }

  private static String q(String schema, String sql) {
    return sql.replace("%s", "\"" + schema + "\"");
  }
}
