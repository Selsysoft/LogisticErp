import CloseIcon from "@mui/icons-material/Close";
import { Box, Button, Dialog, DialogContent, DialogTitle, IconButton } from "@mui/material";
import { useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { TOKENS } from "../../theme";
import type { ChatScope } from "./chatApi";
import { ChatThread } from "./ChatThread";

/**
 * Bir kaydın (masraf, avans …) mesajlarını açan düğme (sofor.md SFR-020): yazılan mesaj aynı satır
 * olarak genel akışta ve sefer sohbetinde de görünür.
 */
export function ContextChatButton({ scope, title }: { scope: ChatScope; title: string }) {
  const { t } = useTranslation();
  const titleId = useId();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button size="small" onClick={() => setOpen(true)}>
        {t("chat.context")}
      </Button>
      {open && (
        <Dialog
          open
          fullWidth
          maxWidth="sm"
          aria-labelledby={titleId}
          onClose={(_event, reason) => {
            if (reason !== "backdropClick") setOpen(false);
          }}
        >
          <DialogTitle
            id={titleId}
            sx={{
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
              gap: 1.5,
              pr: 1.5,
            }}
          >
            <Box component="span" sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
              {title}
            </Box>
            <IconButton
              size="small"
              aria-label={t("common.close")}
              title={t("common.close")}
              onClick={() => setOpen(false)}
              sx={{
                flexShrink: 0,
                width: { xs: 40, sm: 34 },
                height: { xs: 40, sm: 34 },
                minWidth: { xs: 40, sm: 34 },
                minHeight: { xs: 40, sm: 34 },
                borderRadius: 1,
                border: `1px solid ${TOKENS.depth.outlinedBorder}`,
                bgcolor: "#ffffff",
                color: TOKENS.text.primary,
                boxShadow: TOKENS.depth.outlined,
                "&:hover": {
                  bgcolor: "#eef2f7",
                  borderColor: TOKENS.text.secondary,
                  color: TOKENS.text.primary,
                },
                "&:active": {
                  bgcolor: "#e2e8f0",
                  boxShadow: TOKENS.depth.outlinedPressed,
                },
              }}
            >
              <CloseIcon fontSize="small" />
            </IconButton>
          </DialogTitle>
          <DialogContent sx={{ pt: 2 }}>
            <ChatThread scope={scope} />
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
