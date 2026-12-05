import { Box, Breadcrumbs, Link, Stack, Typography } from "@mui/material";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { TOKENS } from "../theme";

export interface TrailItem {
  label: string;
  /** Verilirse bağlantı; son adım her zaman geçerli sayfa (düz metin). */
  to?: string;
}

/**
 * Sayfa başlığı + kırıntı yolu (P5-F2a, T3; 05 §5 yeni ekran kalıbı). Başlık `h1` 20 px. Kırıntıda
 * modül adı her zaman DÜZ METİN (bağlantı değil; gezinme testleri bozulmasın); ara adımlar `to`
 * verilirse bağlantı, son adım `aria-current="page"`.
 */
export function PageHeader({
  title,
  subtitle,
  module,
  trail = [],
  actions,
}: {
  title: ReactNode;
  subtitle?: ReactNode;
  /** Modül adı (ör. "Filo"): kırıntının ilk adımı, düz metin. */
  module?: string;
  trail?: TrailItem[];
  actions?: ReactNode;
}) {
  const { t } = useTranslation();
  const steps: TrailItem[] = [...(module ? [{ label: module }] : []), ...trail];
  return (
    <Box
      component="header"
      sx={{
        mb: 1.5,
        px: 2,
        py: 1.25,
        backgroundColor: TOKENS.box.background,
        borderRadius: `${TOKENS.radius}px`,
        borderLeft: `4px solid ${TOKENS.primary.main}`,
        boxShadow: TOKENS.depth.header,
      }}
    >
      {steps.length > 0 && (
        <Breadcrumbs
          aria-label={t("common.breadcrumb", { defaultValue: "Kırıntı yolu" })}
          sx={{ mb: 0.25, fontSize: 12 }}
        >
          {steps.map((step, index) => {
            const last = index === steps.length - 1;
            const isModule = Boolean(module) && index === 0;
            if (!last && !isModule && step.to) {
              return (
                <Link
                  key={`${index}-${step.label}`}
                  component={RouterLink}
                  to={step.to}
                  color="primary"
                  underline="hover"
                >
                  {step.label}
                </Link>
              );
            }
            return (
              <Typography
                key={`${index}-${step.label}`}
                component="span"
                color={last ? "text.primary" : "text.secondary"}
                aria-current={last ? "page" : undefined}
                sx={{ fontSize: "inherit" }}
              >
                {step.label}
              </Typography>
            );
          })}
        </Breadcrumbs>
      )}
      <Stack
        direction="row"
        alignItems="center"
        justifyContent="space-between"
        flexWrap="wrap"
        gap={1}
      >
        <Box sx={{ minWidth: 0 }}>
          <Typography
            component="h1"
            sx={{ fontSize: TOKENS.font.pageTitle, fontWeight: 700, m: 0, lineHeight: 1.3 }}
          >
            {title}
          </Typography>
          {subtitle && (
            <Typography variant="body2" color="text.secondary">
              {subtitle}
            </Typography>
          )}
        </Box>
        {actions && (
          <Stack direction="row" gap={1} flexWrap="wrap" alignItems="center">
            {actions}
          </Stack>
        )}
      </Stack>
    </Box>
  );
}
