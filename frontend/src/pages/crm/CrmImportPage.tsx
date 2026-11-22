import { Box, Paper, Tab, Tabs } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { CrmImportPanel } from "./import/CrmImportPanel";

type ImportTab = "customers" | "tariffs";
const TABS: ImportTab[] = ["customers", "tariffs"];

/** CRM içe aktarma ekranı (P5-F0/F6): müşteri kartı ve tarife sekmeleri. */
export function CrmImportPage() {
  const { t } = useTranslation();
  const [tab, setTab] = useState<ImportTab>("customers");
  return (
    <Paper>
      <Tabs
        value={tab}
        onChange={(_, value: ImportTab) => setTab(value)}
        aria-label={t("crmImport.tabsLabel")}
      >
        {TABS.map((key) => (
          <Tab
            key={key}
            value={key}
            id={`crm-import-tab-${key}`}
            aria-controls={`crm-import-panel-${key}`}
            label={t(`crmImport.tabs.${key}`)}
          />
        ))}
      </Tabs>
      <Box role="tabpanel" id={`crm-import-panel-${tab}`} aria-labelledby={`crm-import-tab-${tab}`}>
        <CrmImportPanel key={tab} kind={tab} />
      </Box>
    </Paper>
  );
}
