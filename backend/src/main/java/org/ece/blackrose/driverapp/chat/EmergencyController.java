package org.ece.blackrose.driverapp.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.driverapp.chat.EmergencyService.EmergencyRequest;
import org.ece.blackrose.driverapp.chat.EmergencyService.EmergencyResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Şoförün acil konum ucu (sofor.md §16). */
@RestController
public class EmergencyController {

  public record EmergencyBody(
      @NotNull UUID clientId,
      @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
      @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
      @DecimalMin("0") BigDecimal accuracy,
      @NotNull Instant capturedAt,
      UUID shipmentId,
      @Size(max = 500) String note,
      boolean queued) {}

  private final EmergencyService emergency;

  public EmergencyController(EmergencyService emergency) {
    this.emergency = emergency;
  }

  @PostMapping("/api/v1/driver/emergency")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('DRIVER_APP')")
  EmergencyResponse send(@Valid @RequestBody EmergencyBody body) {
    return emergency.send(
        new EmergencyRequest(
            body.clientId(),
            body.latitude(),
            body.longitude(),
            body.accuracy(),
            body.capturedAt(),
            body.shipmentId(),
            body.note(),
            body.queued()));
  }
}
