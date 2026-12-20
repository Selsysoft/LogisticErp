package org.ece.blackrose.driverapp.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.service.DriverTripDocumentService;
import org.ece.blackrose.driverapp.service.DriverTripDocumentService.TripDocument;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.shipment.service.ShipmentDocumentService.RenderedPdf;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Şoförün sefer belgeleri (sofor.md §18, SFR-F09): CMR, yüklenen irsaliye, POD imza/fotoğraf. */
@RestController
public class DriverTripDocumentController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";

  private final DriverTripDocumentService service;

  public DriverTripDocumentController(DriverTripDocumentService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/driver/trips/{id}/documents")
  @PreAuthorize(DRIVER)
  List<TripDocument> list(@PathVariable UUID id) {
    return service.list(id);
  }

  @GetMapping("/api/v1/driver/trips/{id}/documents/cmr")
  @PreAuthorize(DRIVER)
  ResponseEntity<byte[]> cmr(@PathVariable UUID id) {
    RenderedPdf pdf = service.cmr(id);
    return inline(pdf.fileName(), MediaType.APPLICATION_PDF_VALUE, pdf.content());
  }

  @GetMapping("/api/v1/driver/trips/{id}/documents/files/{fileId}")
  @PreAuthorize(DRIVER)
  ResponseEntity<byte[]> file(@PathVariable UUID id, @PathVariable UUID fileId) {
    FileService.Download download = service.file(id, fileId);
    try (var content = download.content()) {
      return inline(
          download.file().getFileName(), download.file().getContentType(), content.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static ResponseEntity<byte[]> inline(String name, String type, byte[] body) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(type))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(name, StandardCharsets.UTF_8).build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(body);
  }
}
