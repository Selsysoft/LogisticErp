package org.ece.blackrose.driverapp.service;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.shipment.service.ShipmentDocumentService;
import org.ece.blackrose.shipment.service.ShipmentDocumentService.RenderedPdf;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Şoförün sefer belgeleri (sofor.md §18, SFR-F09-001): yalnız kendi seferinin CMR'ı, sevkiyata
 * yüklenen irsaliye (hazır tür {@code WAYBILL}, A-8) ve POD'un imza ile teslim fotoğrafı (A-9).
 * Sevkiyatın diğer dosyaları (masraf fişleri, kantar, "Teslim evrakı" yüklemeleri…) açılmaz: erişim
 * yalnız bu sabit listeye.
 */
@Service
public class DriverTripDocumentService {

  public enum Kind {
    CMR,
    WAYBILL,
    SIGNATURE,
    DELIVERY_PHOTO
  }

  /** {@code fileId} CMR'da null (PDF ayrı uçtan üretilir). */
  @Schema(name = "DriverTripDocument")
  public record TripDocument(
      Kind kind, UUID fileId, String fileName, String contentType, Instant createdAt) {}

  @PersistenceContext private EntityManager entityManager;
  private final CurrentDriver currentDriver;
  private final ShipmentDocumentService shipmentDocuments;
  private final FileService files;

  public DriverTripDocumentService(
      CurrentDriver currentDriver, ShipmentDocumentService shipmentDocuments, FileService files) {
    this.currentDriver = currentDriver;
    this.shipmentDocuments = shipmentDocuments;
    this.files = files;
  }

  @Transactional(readOnly = true)
  public List<TripDocument> list(UUID shipmentId) {
    ownTrip(shipmentId);
    List<TripDocument> out = new ArrayList<>();
    shipmentDocuments
        .cmrNumber(shipmentId)
        .ifPresent(
            number ->
                out.add(
                    new TripDocument(Kind.CMR, null, number + ".pdf", "application/pdf", null)));
    out.addAll(files(shipmentId));
    return out;
  }

  @Transactional(readOnly = true)
  public RenderedPdf cmr(UUID shipmentId) {
    ownTrip(shipmentId);
    return shipmentDocuments
        .cmrForDriver(shipmentId)
        .orElseThrow(DriverTripDocumentService::notFound);
  }

  @Transactional(readOnly = true)
  public FileService.Download file(UUID shipmentId, UUID fileId) {
    ownTrip(shipmentId);
    boolean allowed = files(shipmentId).stream().anyMatch(d -> fileId.equals(d.fileId()));
    if (!allowed) {
      throw notFound();
    }
    return files.openGenerated(fileId);
  }

  /**
   * İzinli dosyalar: türü {@code WAYBILL} olan yüklemeler; türsüz (şoför uygulamasından gelen)
   * {@code imza-*} ve {@code teslim-foto-*} görselleri.
   */
  @SuppressWarnings("unchecked")
  private List<TripDocument> files(UUID shipmentId) {
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                """
                select f.id, f.file_name, f.content_type, f.created_at,
                       case when t.code = 'WAYBILL' then 'WAYBILL'
                            when i.id is null and f.file_name like 'imza-%' then 'SIGNATURE'
                            when i.id is null and f.file_name like 'teslim-foto-%'
                                 then 'DELIVERY_PHOTO'
                       end as kind
                from stored_file f
                left join shipment_file_info i on i.file_id = f.id and i.deleted = false
                left join shipment_document_type t on t.id = i.document_type_id
                where f.owner_type = 'SHIPMENT' and f.owner_id = :shipment and f.deleted = false
                order by f.created_at
                """)
            .setParameter("shipment", shipmentId)
            .getResultList();
    List<TripDocument> out = new ArrayList<>();
    for (Object[] r : rows) {
      if (r[4] == null) {
        continue;
      }
      out.add(
          new TripDocument(
              Kind.valueOf((String) r[4]),
              (UUID) r[0],
              (String) r[1],
              (String) r[2],
              r[3] instanceof java.sql.Timestamp ts
                  ? ts.toInstant()
                  : r[3] instanceof java.time.OffsetDateTime odt
                      ? odt.toInstant()
                      : (Instant) r[3]));
    }
    return out;
  }

  private void ownTrip(UUID shipmentId) {
    Driver driver = currentDriver.require();
    currentDriver.requireOwnTrip(driver, shipmentId);
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Belge bulunamadı.");
  }
}
