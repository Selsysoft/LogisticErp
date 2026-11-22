import { Tab, Tabs } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";

export interface ModuleTab {
  path: string;
  /** i18n anahtarı. */
  label: string;
}

/**
 * Modül düzenlerinin ortak sekme şeridi (P4b-F0): sekmeler gerçek bağlantıdır, kaydırılabilir ve
 * dar ekranda da kaydırma düğmeleri görünür (`allowScrollButtonsMobile`; yoksa xs'te sağdaki
 * sekmelere ulaşılamıyordu). `value` seçili sekmenin yolu; hiçbiri değilse `false`.
 */
export function ModuleTabs({
  tabs,
  value,
  label,
}: {
  tabs: ModuleTab[];
  value: string | false;
  /** Sekme listesinin erişilebilir adı (genellikle modül adı). */
  label: string;
}) {
  const { t } = useTranslation();
  return (
    <Tabs
      value={value}
      variant="scrollable"
      scrollButtons="auto"
      allowScrollButtonsMobile
      aria-label={label}
      sx={{ mb: 3, borderBottom: 1, borderColor: "divider" }}
    >
      {tabs.map((tab) => (
        <Tab
          key={tab.path}
          value={tab.path}
          label={t(tab.label)}
          component={RouterLink}
          to={tab.path}
        />
      ))}
    </Tabs>
  );
}
