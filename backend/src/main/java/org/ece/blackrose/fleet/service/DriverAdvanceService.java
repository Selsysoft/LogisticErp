package org.ece.blackrose.fleet.service;

import java.util.UUID;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService.DirectAdvance;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAdvanceRequest;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücüye ofisten doğrudan avans: para hesaptan çıkar, sürücü carisine BORÇ yazılır. P4b-B2a'dan
 * beri ofis kanallı avans talebi açılıp aynı işlemde ödenir ({@link DriverAdvanceRequestService});
 * ödeme açıklaması sunucuda (talep no, sürücü, ödeyen) kurulur. P5-B4: ödemeden önce sürücünün
 * personel kartı ve sürücünün şirketine bağlı personel carisi güvenceye alınır.
 */
@Service
public class DriverAdvanceService {

  private final DriverAdvanceRequestService requests;
  private final PersonnelService personnel;

  public DriverAdvanceService(DriverAdvanceRequestService requests, PersonnelService personnel) {
    this.requests = requests;
    this.personnel = personnel;
  }

  @Transactional
  public DirectAdvance giveAdvance(
      UUID driverId, DriverAdvanceRequest request, String idempotencyKey) {
    personnel.accountForDriver(driverId);
    return requests.giveDirect(driverId, request, idempotencyKey);
  }
}
