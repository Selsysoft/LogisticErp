package org.ece.blackrose.fleet.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.ece.blackrose.fleet.service.FleetImportService;
import org.ece.blackrose.fleet.service.FleetImportService.Result;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Araç, dorse ve sürücü toplu içe aktarma (DA-2 2.6): şablon, önizleme, ya-hep-ya-hiç kayıt. */
@RestController
@RequestMapping("/api/v1/fleet/import")
public class FleetImportController {

  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final FleetImportService imports;

  public FleetImportController(FleetImportService imports) {
    this.imports = imports;
  }

  @GetMapping("/template")
  @PreAuthorize(EDIT)
  ResponseEntity<byte[]> template() {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(FleetImportService.CONTENT_TYPE))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(FleetImportService.TEMPLATE_NAME, StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(imports.template());
  }

  @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(EDIT)
  Result preview(
      @RequestParam MultipartFile file,
      @RequestParam(defaultValue = "false") boolean updateExisting)
      throws IOException {
    return imports.preview(file.getOriginalFilename(), file.getBytes(), updateExisting);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(EDIT)
  Result apply(
      @RequestParam MultipartFile file,
      @RequestParam(defaultValue = "false") boolean updateExisting)
      throws IOException {
    return imports.apply(file.getOriginalFilename(), file.getBytes(), updateExisting);
  }
}
