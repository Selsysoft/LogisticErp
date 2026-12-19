package org.ece.blackrose.driverapp.chat;

import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.chat.ChatDtos.AnnouncementRequest;
import org.ece.blackrose.driverapp.chat.ChatDtos.AnnouncementResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.ConversationResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.EditMessageRequest;
import org.ece.blackrose.driverapp.chat.ChatDtos.MessageResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.RecentTrip;
import org.ece.blackrose.driverapp.chat.ChatDtos.UnreadResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.VersionResponse;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessageService.Draft;
import org.ece.blackrose.files.FileService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Şoför sohbeti uçları (sofor.md §15). Gönderim çok parçalıdır (metin, isteğe bağlı fotoğraf/PDF).
 * Ofis uçları tüm ofis rollerine açıktır; servis sürücü-yalnız kullanıcıyı reddeder ve iş yeri
 * kapsamını uygular.
 */
@RestController
public class DriverMessageController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";
  private static final String OFFICE = "isAuthenticated()";

  private final DriverMessageService chat;

  public DriverMessageController(DriverMessageService chat) {
    this.chat = chat;
  }

  // --- şoför

  @GetMapping("/api/v1/driver/messages")
  @PreAuthorize(DRIVER)
  List<MessageResponse> mine(
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) ContextType contextType,
      @RequestParam(required = false) UUID contextId) {
    return chat.listForDriver(shipmentId, contextType, contextId);
  }

  @PostMapping(value = "/api/v1/driver/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DRIVER)
  MessageResponse send(
      @RequestParam(required = false) UUID clientId,
      @RequestParam(required = false) String body,
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) ContextType contextType,
      @RequestParam(required = false) UUID contextId,
      @RequestParam(required = false) MultipartFile file) {
    return chat.sendAsDriver(new Draft(clientId, body, shipmentId, contextType, contextId, file));
  }

  @GetMapping("/api/v1/driver/messages/unread-count")
  @PreAuthorize(DRIVER)
  UnreadResponse unread() {
    return new UnreadResponse(chat.unreadForDriver());
  }

  @PostMapping("/api/v1/driver/messages/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DRIVER)
  void read() {
    chat.readAllAsDriver();
  }

  // --- ortak (gönderen ve konuşmanın tarafı)

  @PutMapping("/api/v1/messages/{id}")
  @PreAuthorize("isAuthenticated()")
  MessageResponse edit(@PathVariable UUID id, @Valid @RequestBody EditMessageRequest request) {
    return chat.edit(id, request.body());
  }

  @PostMapping("/api/v1/messages/{id}/retract")
  @PreAuthorize("isAuthenticated()")
  MessageResponse retract(@PathVariable UUID id) {
    return chat.retract(id);
  }

  @GetMapping("/api/v1/messages/{id}/file")
  @PreAuthorize("isAuthenticated()")
  ResponseEntity<byte[]> file(@PathVariable UUID id) {
    FileService.Download download = chat.file(id);
    try (var content = download.content()) {
      return ResponseEntity.ok()
          .contentType(MediaType.parseMediaType(download.file().getContentType()))
          .header(
              HttpHeaders.CONTENT_DISPOSITION,
              ContentDisposition.inline()
                  .filename(download.file().getFileName(), java.nio.charset.StandardCharsets.UTF_8)
                  .build()
                  .toString())
          .header("X-Content-Type-Options", "nosniff")
          .body(content.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  // --- ofis (Şoför Masası)

  @GetMapping("/api/v1/fleet/driver-messages/conversations")
  @PreAuthorize(OFFICE)
  List<ConversationResponse> conversations(@RequestParam(required = false) String q) {
    return chat.conversations(q);
  }

  @GetMapping("/api/v1/fleet/drivers/{driverId}/messages")
  @PreAuthorize(OFFICE)
  List<MessageResponse> driverMessages(
      @PathVariable UUID driverId,
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) ContextType contextType,
      @RequestParam(required = false) UUID contextId) {
    return chat.listForOffice(driverId, shipmentId, contextType, contextId);
  }

  @PostMapping(
      value = "/api/v1/fleet/drivers/{driverId}/messages",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(OFFICE)
  MessageResponse sendToDriver(
      @PathVariable UUID driverId,
      @RequestParam(required = false) UUID clientId,
      @RequestParam(required = false) String body,
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) ContextType contextType,
      @RequestParam(required = false) UUID contextId,
      @RequestParam(required = false) MultipartFile file) {
    return chat.sendAsOffice(
        driverId, new Draft(clientId, body, shipmentId, contextType, contextId, file));
  }

  @PostMapping("/api/v1/fleet/drivers/{driverId}/messages/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(OFFICE)
  void officeRead(@PathVariable UUID driverId) {
    chat.readAllAsOffice(driverId);
  }

  @GetMapping("/api/v1/fleet/drivers/{driverId}/recent-trips")
  @PreAuthorize(OFFICE)
  List<RecentTrip> recentTrips(@PathVariable UUID driverId) {
    return chat.recentTrips(driverId);
  }

  @GetMapping("/api/v1/fleet/driver-messages/{id}/versions")
  @PreAuthorize(OFFICE)
  List<VersionResponse> versions(@PathVariable UUID id) {
    return chat.versions(id);
  }

  @PostMapping("/api/v1/fleet/driver-messages/announcements")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(OFFICE)
  AnnouncementResponse announce(@Valid @RequestBody AnnouncementRequest request) {
    return chat.announce(request.body(), request.driverIds());
  }
}
