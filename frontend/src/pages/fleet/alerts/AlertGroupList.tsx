import ExpandLessIcon from "@mui/icons-material/ExpandLess";
import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import { Box, IconButton, Link, Stack, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { TOKENS } from "../../../theme";
import { AlertSeverityChip, alertDueText, alertItemName } from "./AlertParts";
import { subjectPath, type AlertGroup } from "./alertTypes";

/** Tek varlık grubu: başlık (ad, "N uyarı", en kötü seviye) ve açılınca kalemler. */
function GroupRow({ group, idPrefix }: { group: AlertGroup; idPrefix: string }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const path = subjectPath(group.subjectType, group.subjectId);
  const listId = `${idPrefix}-${group.subjectType}-${group.subjectId}`;
  return (
    <Box sx={{ borderBottom: `1px solid ${TOKENS.divider}`, py: 0.5 }}>
      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
        <IconButton
          size="small"
          aria-expanded={open}
          aria-controls={listId}
          aria-label={t("alerts.group.toggle", { name: group.subjectName })}
          onClick={() => setOpen(!open)}
        >
          {open ? <ExpandLessIcon /> : <ExpandMoreIcon />}
        </IconButton>
        <Typography component="span" sx={{ fontWeight: 600 }}>
          {group.subjectName}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          {t(`alerts.subjectType.${group.subjectType}`)} ·{" "}
          {t("alerts.group.count", { count: group.items.length })}
        </Typography>
        <AlertSeverityChip severity={group.worstSeverity} />
      </Stack>
      {open && (
        <Box component="ul" id={listId} sx={{ listStyle: "none", m: 0, pl: 5, pb: 0.5 }}>
          {group.items.map((item) => (
            <Box
              component="li"
              key={item.key}
              sx={{ display: "flex", gap: 1, flexWrap: "wrap", alignItems: "center", py: 0.25 }}
            >
              <AlertSeverityChip severity={item.severity} />
              {path ? (
                <Link component={RouterLink} to={path}>
                  {alertItemName(t, item)}
                </Link>
              ) : (
                <span>{alertItemName(t, item)}</span>
              )}
              <Typography variant="caption" color="text.secondary">
                {alertDueText(t, item)}
              </Typography>
            </Box>
          ))}
        </Box>
      )}
    </Box>
  );
}

/** Varlık bazlı gruplar (sunucu sırası korunur; istemcide yeniden sıralama yok). */
export function AlertGroupList({
  groups,
  idPrefix,
}: {
  groups: readonly AlertGroup[];
  idPrefix: string;
}) {
  return (
    <Box>
      {groups.map((group) => (
        <GroupRow
          key={`${group.subjectType}-${group.subjectId}`}
          group={group}
          idPrefix={idPrefix}
        />
      ))}
    </Box>
  );
}
