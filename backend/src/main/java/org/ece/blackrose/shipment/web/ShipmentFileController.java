package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.shipment.service.ShipmentFileService;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.CreateFileTypeRequest;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.FileTypeResponse;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.ShipmentFileResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Sefer dosyası türleri ve türlü yükleme (P6-B2). Önizleme: GET /api/v1/files/{id}/preview. */
@Validated
@RestController
@RequestMapping("/api/v1/shipment")
public class ShipmentFileController {

  private static final String VIEW = "hasAuthority('SHIPMENT_VIEW')";
  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";

  private final ShipmentFileService service;

  public ShipmentFileController(ShipmentFileService service) {
    this.service = service;
  }

  @GetMapping("/file-types")
  @PreAuthorize(VIEW)
  List<FileTypeResponse> listTypes(@RequestParam(defaultValue = "false") boolean activeOnly) {
    return service.listTypes(activeOnly);
  }

  @PostMapping("/file-types")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  FileTypeResponse createType(@Valid @RequestBody CreateFileTypeRequest request) {
    return service.createType(request);
  }

  @GetMapping("/shipments/{id}/files")
  @PreAuthorize(VIEW)
  List<ShipmentFileResponse> list(@PathVariable UUID id) {
    return service.list(id);
  }

  @PostMapping(value = "/shipments/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  ShipmentFileResponse upload(
      @PathVariable UUID id,
      @RequestParam UUID documentTypeId,
      @RequestParam(required = false) @Size(max = 100) String documentNo,
      @RequestParam(required = false) @Size(max = 500) String description,
      @RequestPart("file") MultipartFile file) {
    return service.upload(id, documentTypeId, documentNo, description, file);
  }
}
