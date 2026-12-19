package org.ece.blackrose.driverapp.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {

  private ChatDtos() {}

  /**
   * Mesaj görünümü. {@code body}: şoföre geri çekilmiş mesajın metni gösterilmez, ofise gösterilir
   * (sofor.md SFR-030 c). {@code seen}: gönderenin mesajı karşı taraf okudu mu.
   */
  public record MessageResponse(
      UUID id,
      UUID driverId,
      boolean fromDriver,
      boolean mine,
      String senderName,
      DriverMessage.Kind kind,
      String body,
      UUID shipmentId,
      String shipmentNumber,
      DriverMessage.ContextType contextType,
      UUID contextId,
      String fileName,
      String fileType,
      Instant createdAt,
      Instant editedAt,
      boolean retracted,
      boolean editable,
      boolean seen) {}

  public record EditMessageRequest(@NotBlank @Size(max = 2000) String body) {}

  public record VersionResponse(String body, Instant replacedAt) {}

  public record UnreadResponse(long count) {}

  /** Şoför Masası listesi: konuşma başına son mesaj ve bu kullanıcının okumadığı sayı. */
  public record ConversationResponse(
      UUID driverId,
      String driverName,
      String driverCode,
      Instant lastAt,
      String lastBody,
      boolean lastFromDriver,
      long unread,
      boolean emergency) {}

  public record RecentTrip(UUID id, String number, String status, Instant plannedPickup) {}

  public record AnnouncementRequest(
      @NotBlank @Size(max = 2000) String body, List<UUID> driverIds) {}

  public record AnnouncementResponse(UUID announcementId, int recipients) {}
}
