import { Navigate } from "react-router-dom";
import { paymentApprovalPath } from "../../zto/finans/navItems";

/**
 * Onay kutusu (MUI sekmesi): talepler (avans, sürücü masrafı, ödeme talebi) ZTO Ödeme Onay
 * ekranında işlenir; ayrı bir boş iskelet göstermek yerine oraya yönlendirir.
 */
export function ApprovalsPage() {
  return <Navigate to={paymentApprovalPath()} replace />;
}
