import { Button, Dialog, DialogContent, DialogTitle } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import type { ChatScope } from "./chatApi";
import { ChatThread } from "./ChatThread";

/**
 * Bir kaydın (masraf, avans …) mesajlarını açan düğme (sofor.md SFR-020): yazılan mesaj aynı satır
 * olarak genel akışta ve sefer sohbetinde de görünür.
 */
export function ContextChatButton({ scope, title }: { scope: ChatScope; title: string }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button size="small" onClick={() => setOpen(true)}>
        {t("chat.context")}
      </Button>
      {open && (
        <Dialog open fullWidth maxWidth="sm" onClose={() => setOpen(false)}>
          <DialogTitle>{title}</DialogTitle>
          <DialogContent>
            <ChatThread scope={scope} />
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
