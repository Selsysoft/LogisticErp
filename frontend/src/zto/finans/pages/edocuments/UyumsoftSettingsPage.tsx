import { Alert, Link } from "@mui/material";
import { Link as RouterLink } from "react-router-dom";
import { formDefaultCompanyId, useActiveCompanyId } from "../../../../auth/companyStore";
import { useAuthStore } from "../../../../auth/authStore";
import { CompanyEDocumentTab } from "../definitions/CompanyEDocumentTab";

/** Uyumsoft e-belge ayarları, kullanıcının aktif veya varsayılan şirketine aittir. */
export function UyumsoftSettingsPage() {
  const companies = useAuthStore((state) => state.me?.companies);
  const activeCompanyId = useActiveCompanyId();
  const companyId = formDefaultCompanyId(activeCompanyId, companies);
  const company = companies?.find((candidate) => candidate.id === companyId);

  if (!companyId || !company) {
    return (
      <Alert
        severity="warning"
        action={
          <Link component={RouterLink} to="/zto-finans/tanimlar/sirketler">
            Şirketleri aç
          </Link>
        }
      >
        Uyumsoft ayarlarını açmak için önce erişebildiğin bir şirket seçilmeli.
      </Alert>
    );
  }

  return <CompanyEDocumentTab companyId={companyId} />;
}
