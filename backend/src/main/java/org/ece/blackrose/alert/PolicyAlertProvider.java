package org.ece.blackrose.alert;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;
import org.ece.blackrose.fleet.policy.VehiclePolicy;
import org.ece.blackrose.fleet.policy.VehiclePolicyRepository;
import org.springframework.stereotype.Component;

/**
 * Belge üretmeyen poliçe türlerinin (MTV) bitişi: araç ve tür başına en geç biten etkin kayıt.
 * Trafik, kasko ve CMR poliçesi aracın belgesini yenilediğinden belge sağlayıcısında sayılır;
 * burada tekrar sayılmaz (aynı tür hem belge hem poliçe olarak iki uyarı vermez). Sonlandırılmış
 * (araç satıldı) kayıt uyarı üretmez. Tek sorgu.
 */
@Component
class PolicyAlertProvider implements AlertProvider {

  private static final List<PolicyType> WITHOUT_DOCUMENT =
      Arrays.stream(PolicyType.values()).filter(type -> type.documentType() == null).toList();

  private final VehiclePolicyRepository policies;

  PolicyAlertProvider(VehiclePolicyRepository policies) {
    this.policies = policies;
  }

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    Map<String, VehiclePolicy> latest = new HashMap<>();
    for (VehiclePolicy policy :
        policies.findByStatusAndTypeIn(PolicyStatus.ACTIVE, WITHOUT_DOCUMENT)) {
      if (context.vehicles().containsKey(policy.getVehicleId())) {
        latest.merge(
            policy.getVehicleId() + ":" + policy.getType(),
            policy,
            (a, b) -> a.getEndDate().isAfter(b.getEndDate()) ? a : b);
      }
    }
    List<AlertItem> items = new ArrayList<>();
    for (VehiclePolicy policy : latest.values()) {
      if (policy.getTerminatedOn() != null) {
        continue;
      }
      AlertSeverity severity = context.byDate(policy.getEndDate());
      if (severity != null) {
        Vehicle vehicle = context.vehicles().get(policy.getVehicleId());
        items.add(
            context.dated(
                AlertCategory.POLICY,
                severity,
                Subject.of(vehicle),
                policy.getType().name(),
                null,
                policy.getEndDate()));
      }
    }
    return items;
  }
}
