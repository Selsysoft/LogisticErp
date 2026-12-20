package org.ece.blackrose.driverapp.document;

import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.DecisionBody;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.MyDocumentRow;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.RejectBody;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.SubmissionResponse;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Evraklarım (sofor.md SFR-F08). Şoför uçları DRIVER_APP; ofis kuyruğu FLEET_VIEW, karar FLEET_EDIT
 * (Filo Müdürü; PATRON tüm izinlere sahiptir — A-4).
 */
@RestController
public class DocumentSubmissionController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";

  private final DocumentSubmissionService service;

  public DocumentSubmissionController(DocumentSubmissionService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/driver/documents")
  @PreAuthorize(DRIVER)
  List<MyDocumentRow> mine() {
    return service.mine();
  }

  @GetMapping("/api/v1/driver/documents/types")
  @PreAuthorize(DRIVER)
  List<MyDocumentRow> types() {
    return service.submittableTypes();
  }

  @PostMapping(
      value = "/api/v1/driver/documents/submissions",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DRIVER)
  @SuppressWarnings("java:S107")
  SubmissionResponse submit(
      @RequestParam UUID clientId,
      @RequestParam(required = false) DocumentType complianceType,
      @RequestParam(required = false) UUID personnelTypeId,
      @RequestParam(required = false) String number,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate issuedOn,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate expiresOn,
      @RequestParam(required = false) String note,
      @RequestParam(name = "file", required = false) List<MultipartFile> file) {
    return service.submit(
        clientId, complianceType, personnelTypeId, number, issuedOn, expiresOn, note, file);
  }

  @GetMapping("/api/v1/driver/documents/submissions/{id}/files/{fileId}")
  @PreAuthorize(DRIVER)
  ResponseEntity<byte[]> myFile(@PathVariable UUID id, @PathVariable UUID fileId) {
    FileService.Download download = service.myFile(id, fileId);
    try (var content = download.content()) {
      return ResponseEntity.ok()
          .contentType(MediaType.parseMediaType(download.file().getContentType()))
          .header(
              HttpHeaders.CONTENT_DISPOSITION,
              ContentDisposition.inline()
                  .filename(download.file().getFileName(), StandardCharsets.UTF_8)
                  .build()
                  .toString())
          .header("X-Content-Type-Options", "nosniff")
          .body(content.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @GetMapping("/api/v1/fleet/document-submissions")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  List<SubmissionResponse> list(@RequestParam(defaultValue = "true") boolean open) {
    return service.list(open);
  }

  @PostMapping("/api/v1/fleet/document-submissions/{id}/approve")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  SubmissionResponse approve(
      @PathVariable UUID id, @Valid @RequestBody(required = false) DecisionBody body) {
    return service.approve(id, body);
  }

  @PostMapping("/api/v1/fleet/document-submissions/{id}/reject")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  SubmissionResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectBody body) {
    return service.reject(id, body);
  }
}
