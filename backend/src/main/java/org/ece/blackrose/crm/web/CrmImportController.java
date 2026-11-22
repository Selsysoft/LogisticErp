package org.ece.blackrose.crm.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.ece.blackrose.crm.service.CrmImportService;
import org.ece.blackrose.crm.service.CrmImportService.ImportKind;
import org.ece.blackrose.crm.service.CrmImportService.Result;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Müşteri kartı ve tarife .csv içe aktarma (P5-B7): şablon, önizleme, kayıt. {@code type} yol
 * parçası "customers" ya da "tariffs"; ikisi de CRM_EDIT ister (tarife yazımı CRM_EDIT'tir).
 */
@RestController
@RequestMapping("/api/v1/crm/import")
public class CrmImportController {

  private static final String EDIT = "hasAuthority('CRM_EDIT')";

  private final CrmImportService imports;

  public CrmImportController(CrmImportService imports) {
    this.imports = imports;
  }

  @GetMapping("/{type}/template")
  @PreAuthorize(EDIT)
  ResponseEntity<byte[]> template(@PathVariable String type) {
    ImportKind kind = ImportKind.of(type);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(CrmImportService.CONTENT_TYPE))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(CrmImportService.templateName(kind), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(imports.template(kind));
  }

  @PostMapping(value = "/{type}/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(EDIT)
  Result preview(
      @PathVariable String type,
      @RequestParam MultipartFile file,
      @RequestParam(defaultValue = "false") boolean updateExisting)
      throws IOException {
    return imports.preview(
        ImportKind.of(type), file.getOriginalFilename(), file.getBytes(), updateExisting);
  }

  @PostMapping(value = "/{type}/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(EDIT)
  Result commit(
      @PathVariable String type,
      @RequestParam MultipartFile file,
      @RequestParam(defaultValue = "false") boolean updateExisting)
      throws IOException {
    return imports.apply(
        ImportKind.of(type), file.getOriginalFilename(), file.getBytes(), updateExisting);
  }
}
