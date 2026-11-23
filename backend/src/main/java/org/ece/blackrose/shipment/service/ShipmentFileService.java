package org.ece.blackrose.shipment.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.audit.AuditNames;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.files.StoredFile;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.ShipmentDocumentType;
import org.ece.blackrose.shipment.domain.ShipmentFileInfo;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentDocumentTypeRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentFileInfoRepository;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.CreateFileTypeRequest;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.FileTypeResponse;
import org.ece.blackrose.shipment.web.ShipmentFileDtos.ShipmentFileResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Sefer dosyasına tür, belge no ve açıklama (P6-B2). Dosyanın kendisi {@link FileService} üzerinden
 * yüklenir (tarama, uzantı beyaz listesi, iş yeri kapsamı); bu servis yalnız tür bilgisini tutar.
 * Tür tanımı kiracı geneli ayardır (LIMITED kullanıcıya kapalı).
 */
@Service
public class ShipmentFileService {

  private static final String OWNER = "SHIPMENT";
  private static final String SETTINGS = "SHIPMENT_FILE_TYPES";
  private static final Set<String> PREVIEWABLE =
      Set.of("application/pdf", "image/png", "image/jpeg");

  private final ShipmentDocumentTypeRepository types;
  private final ShipmentFileInfoRepository infos;
  private final FileService files;
  private final BranchScopeService scope;
  private final AuditService audit;
  private final AuditNames names;

  public ShipmentFileService(
      ShipmentDocumentTypeRepository types,
      ShipmentFileInfoRepository infos,
      FileService files,
      BranchScopeService scope,
      AuditService audit,
      AuditNames names) {
    this.types = types;
    this.infos = infos;
    this.files = files;
    this.scope = scope;
    this.audit = audit;
    this.names = names;
  }

  @Transactional(readOnly = true)
  public List<FileTypeResponse> listTypes(boolean activeOnly) {
    return (activeOnly ? types.findByActiveTrueOrderByNameAsc() : types.findAllByOrderByNameAsc())
        .stream().map(ShipmentFileService::toResponse).toList();
  }

  @Transactional
  public FileTypeResponse createType(CreateFileTypeRequest request) {
    scope.requireAll(SETTINGS);
    String name = request.name().trim();
    if (types.existsByCode(request.code())) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "FILE_TYPE_CODE_TAKEN", "Bu dosya türü kodu kullanımda.");
    }
    if (types.existsByNameIgnoreCase(name)) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "FILE_TYPE_NAME_TAKEN", "Bu dosya türü adı kullanımda.");
    }
    ShipmentDocumentType type = types.save(new ShipmentDocumentType(request.code(), name));
    audit.record(
        AuditEvent.SHIPMENT_FILE_TYPE_SAVED,
        "SHIPMENT_FILE_TYPE:" + type.getId(),
        "CREATE:" + type.getCode());
    return toResponse(type);
  }

  /** Dosyayı yükler (FileService kuralları) ve türünü kaydeder; tür geçersizse dosya yüklenmez. */
  @Transactional
  public ShipmentFileResponse upload(
      UUID shipmentId, UUID typeId, String documentNo, String description, MultipartFile upload) {
    ShipmentDocumentType type =
        types
            .findById(typeId)
            .filter(ShipmentDocumentType::isActive)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "FILE_TYPE_INVALID",
                        "Dosya türü bulunamadı ya da pasif."));
    StoredFile file = files.upload(OWNER, shipmentId, upload);
    ShipmentFileInfo info =
        infos.saveAndFlush(
            new ShipmentFileInfo(
                file.getId(), type.getId(), blank(documentNo), blank(description)));
    return toResponse(file, info, type, names.namesOf(Arrays.asList(file.getCreatedBy())));
  }

  @Transactional(readOnly = true)
  public List<ShipmentFileResponse> list(UUID shipmentId) {
    List<StoredFile> stored = files.list(OWNER, shipmentId);
    Map<UUID, ShipmentFileInfo> byFile =
        infos.findByFileIdIn(stored.stream().map(StoredFile::getId).toList()).stream()
            .collect(Collectors.toMap(ShipmentFileInfo::getFileId, Function.identity()));
    Map<UUID, ShipmentDocumentType> byType =
        types.findAll().stream()
            .collect(Collectors.toMap(ShipmentDocumentType::getId, Function.identity()));
    Map<String, String> users =
        names.namesOf(stored.stream().map(StoredFile::getCreatedBy).toList());
    return stored.stream()
        .map(
            file -> {
              ShipmentFileInfo info = byFile.get(file.getId());
              return toResponse(
                  file, info, info == null ? null : byType.get(info.getDocumentTypeId()), users);
            })
        .toList();
  }

  private static ShipmentFileResponse toResponse(
      StoredFile file,
      ShipmentFileInfo info,
      ShipmentDocumentType type,
      Map<String, String> users) {
    return new ShipmentFileResponse(
        file.getId(),
        file.getFileName(),
        file.getContentType(),
        file.getSizeBytes(),
        PREVIEWABLE.contains(file.getContentType()),
        type == null ? null : type.getId(),
        type == null ? null : type.getCode(),
        type == null ? null : type.getName(),
        info == null ? null : info.getDocumentNo(),
        info == null ? null : info.getDescription(),
        file.getCreatedBy(),
        users.get(file.getCreatedBy()),
        file.getCreatedAt());
  }

  private static FileTypeResponse toResponse(ShipmentDocumentType type) {
    return new FileTypeResponse(
        type.getId(), type.getCode(), type.getName(), type.isBuiltin(), type.isActive());
  }

  private static String blank(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
