package org.ece.blackrose.fleet.service;

import java.util.UUID;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService.DirectAdvance;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAdvanceRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücüye ofisten doğrudan avans: para hesaptan çıkar, sürücü carisine BORÇ yazılır. P4b-B2a'dan
 * beri ofis kanallı avans talebi açılıp aynı işlemde ödenir ({@link DriverAdvanceRequestService});
 * ödeme açıklaması sunucuda (talep no, sürücü, ödeyen) kurulur.
 */
@Service
public class DriverAdvanceService {

  private final DriverAdvanceRequestService requests;

  public DriverAdvanceService(DriverAdvanceRequestService requests) {
    this.requests = requests;
  }

  @Transactional
  public DirectAdvance giveAdvance(
      UUID driverId, DriverAdvanceRequest request, String idempotencyKey) {
    return requests.giveDirect(driverId, request, idempotencyKey);
  }
}
