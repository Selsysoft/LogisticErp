package org.ece.blackrose.fleet.policy;

import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.service.VehicleExpenseReverseGuard;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Etkin poliçe/MTV kaydının masrafı tek başına ters çevrilemez (P7-B6); iptal poliçe kaydından
 * yapılır (belge ve dağıtım da kapanır).
 */
@Component
class PolicyExpenseReverseGuard implements VehicleExpenseReverseGuard {

  private final VehiclePolicyRepository policies;

  PolicyExpenseReverseGuard(VehiclePolicyRepository policies) {
    this.policies = policies;
  }

  @Override
  public void ensureReversible(UUID vehicleExpenseId) {
    if (policies.existsByVehicleExpenseIdAndStatus(vehicleExpenseId, PolicyStatus.ACTIVE)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "POLICY_EXPENSE",
          "Poliçe/MTV gideri poliçe kaydından iptal edilir.");
    }
  }
}
