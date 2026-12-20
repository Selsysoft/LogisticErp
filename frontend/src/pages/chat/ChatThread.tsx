import AttachFileIcon from "@mui/icons-material/AttachFile";
import SendIcon from "@mui/icons-material/Send";
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  Link,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiBlobUrl } from "../../api/client";
import { useDriverQueue } from "../driver/driverQueue";
import { isRetryable, type QueuedOp } from "../driver/offlineQueue";
import { formatDateTime } from "../operations/common";
import {
  type ChatMessage,
  type ChatScope,
  fileUrl,
  useEditMessage,
  useMarkChatRead,
  useMessages,
  useRetractMessage,
  useSendMessage,
} from "./chatApi";

const ACCEPT = "image/png,image/jpeg,application/pdf";

async function openFile(messageId: string) {
  const url = await apiBlobUrl(fileUrl(messageId));
  window.open(url, "_blank", "noopener");
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

function Bubble({ message, side }: { message: ChatMessage; side: ChatScope["side"] }) {
  const { t } = useTranslation();
  const edit = useEditMessage();
  const retract = useRetractMessage();
  const [editing, setEditing] = useState(false);
  const [text, setText] = useState(message.body ?? "");
  const emergency = message.kind === "EMERGENCY";
  const announcement = message.kind === "ANNOUNCEMENT";
  const alignRight = message.mine;

  return (
    <Box
      component="li"
      sx={{ display: "flex", justifyContent: alignRight ? "flex-end" : "flex-start" }}
    >
      <Box
        sx={{
          maxWidth: "85%",
          px: 1.5,
          py: 1,
          borderRadius: 2,
          border: 1,
          borderColor: emergency ? "error.main" : announcement ? "warning.main" : "divider",
          borderLeftWidth: emergency ? 4 : 1,
          bgcolor: alignRight ? "primary.50" : "background.paper",
        }}
      >
        <Typography variant="caption" color="text.secondary" component="div">
          {message.senderName} · {formatDateTime(message.createdAt)}
          {message.shipmentNumber && side === "driver" ? ` · ${message.shipmentNumber}` : ""}
        </Typography>
        {emergency && (
          <Chip size="small" color="error" label={t("chat.emergency")} sx={{ my: 0.5 }} />
        )}
        {announcement && (
          <Chip size="small" color="warning" label={t("chat.announcement")} sx={{ my: 0.5 }} />
        )}
        {editing ? (
          <Stack spacing={1} sx={{ mt: 0.5 }}>
            <TextField
              size="small"
              multiline
              value={text}
              onChange={(event) => setText(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 2000, "aria-label": t("chat.editLabel") } }}
            />
            <Stack direction="row" spacing={1}>
              <Button
                size="small"
                variant="contained"
                disabled={!text.trim() || edit.isPending}
                onClick={() =>
                  edit.mutate(
                    { id: message.id, body: text },
                    { onSuccess: () => setEditing(false) },
                  )
                }
              >
                {t("common.save")}
              </Button>
              <Button size="small" onClick={() => setEditing(false)}>
                {t("common.cancel")}
              </Button>
            </Stack>
          </Stack>
        ) : message.retracted && message.body === null ? (
          <Typography sx={{ fontStyle: "italic" }} color="text.secondary">
            {t("chat.retracted")}
          </Typography>
        ) : (
          <>
            {message.body && (
              <Typography sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>
                {message.body}
              </Typography>
            )}
            {message.fileName && (
              <Link component="button" type="button" onClick={() => void openFile(message.id)}>
                {message.fileType === "application/pdf" ? t("chat.openPdf") : t("chat.openPhoto")}
              </Link>
            )}
          </>
        )}
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", mt: 0.5 }}>
          {message.editedAt && !message.retracted && (
            <Typography variant="caption" color="text.secondary">
              {t("chat.edited")}
            </Typography>
          )}
          {message.retracted && message.body !== null && (
            <Typography variant="caption" color="error">
              {t("chat.retractedOffice")}
            </Typography>
          )}
          {message.mine && message.seen && (
            <Typography variant="caption" color="text.secondary">
              {t("chat.seen")}
            </Typography>
          )}
          {message.editable && !editing && (
            <Button size="small" onClick={() => setEditing(true)}>
              {t("chat.edit")}
            </Button>
          )}
          {message.mine && !message.retracted && message.kind === "MESSAGE" && (
            <Button
              size="small"
              color="error"
              disabled={retract.isPending}
              onClick={() => retract.mutate(message.id)}
            >
              {t("chat.retract")}
            </Button>
          )}
        </Stack>
      </Box>
    </Box>
  );
}

/** Kuyruktaki mesaj bu konuşmaya mı ait (sefer ve bağlam aynı). */
function inScope(op: QueuedOp, scope: ChatScope) {
  return (
    op.kind === "MESSAGE" &&
    (op.fields.shipmentId ?? "") === (scope.shipmentId ?? "") &&
    (op.fields.contextType ?? "") === (scope.contextType ?? "") &&
    (op.fields.contextId ?? "") === (scope.contextId ?? "")
  );
}

/**
 * Yazma kutusu: metin ve isteğe bağlı tek dosya (fotoğraf/PDF). Şoför tarafında bağlantı yoksa
 * mesaj aynı istemci anahtarıyla cihaz kuyruğuna girer (SFR-F10-001).
 */
export function ChatComposer({ scope }: { scope: ChatScope }) {
  const { t } = useTranslation();
  const send = useSendMessage(scope);
  const owner = useDriverQueue((state) => state.owner);
  const enqueue = useDriverQueue((state) => state.enqueue);
  const ops = useDriverQueue((state) => state.ops);
  const [text, setText] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const input = useRef<HTMLInputElement>(null);
  const error =
    send.error instanceof ApiError ? send.error.message : send.error ? String(send.error) : null;
  const waiting = scope.side === "driver" ? ops.filter((op) => inScope(op, scope)) : [];

  const reset = () => {
    setText("");
    setFile(null);
    if (input.current) input.current.value = "";
  };

  const submit = () => {
    if (!text.trim() && !file) return;
    const clientId = crypto.randomUUID();
    send.mutate(
      { body: text, file, clientId },
      {
        onSuccess: reset,
        onError: (cause) => {
          if (scope.side !== "driver" || !owner || !isRetryable(cause)) return;
          const body = text.trim();
          void enqueue({
            kind: "MESSAGE",
            tripId: scope.shipmentId ?? "",
            label: t("chat.queueLabel"),
            fields: {
              body,
              shipmentId: scope.shipmentId ?? "",
              contextType: scope.contextId ? (scope.contextType ?? "") : "",
              contextId: scope.contextType ? (scope.contextId ?? "") : "",
            },
            files: file ? { file } : {},
            clientId,
          }).then(() => {
            send.reset();
            reset();
          });
        },
      },
    );
  };

  return (
    <Stack spacing={1}>
      {waiting.map((op) => (
        <Typography key={op.clientId} variant="body2" color="text.secondary">
          {t("chat.waiting", { body: op.fields.body || t("chat.attachment") })}
        </Typography>
      ))}
      {error && <Alert severity="error">{error}</Alert>}
      {file && (
        <Chip label={file.name} onDelete={() => setFile(null)} sx={{ alignSelf: "flex-start" }} />
      )}
      <Stack direction="row" spacing={1} sx={{ alignItems: "flex-end" }}>
        <input
          ref={input}
          type="file"
          accept={ACCEPT}
          hidden
          onChange={(event) => setFile(event.target.files?.[0] ?? null)}
        />
        <IconButton aria-label={t("chat.attach")} onClick={() => input.current?.click()}>
          <AttachFileIcon />
        </IconButton>
        <TextField
          fullWidth
          multiline
          maxRows={4}
          size="small"
          placeholder={t("chat.placeholder")}
          value={text}
          onChange={(event) => setText(event.target.value)}
          slotProps={{ htmlInput: { maxLength: 2000, "aria-label": t("chat.placeholder") } }}
        />
        <IconButton
          color="primary"
          aria-label={t("chat.send")}
          disabled={send.isPending || (!text.trim() && !file)}
          onClick={submit}
        >
          <SendIcon />
        </IconButton>
      </Stack>
    </Stack>
  );
}

/** Mesaj akışı + yazma kutusu; açılınca karşı tarafın mesajları okundu sayılır. */
export function ChatThread({ scope, compose = true }: { scope: ChatScope; compose?: boolean }) {
  const { t } = useTranslation();
  const messages = useMessages(scope);
  const markRead = useMarkChatRead(scope);
  const count = messages.data?.length ?? 0;
  const { mutate } = markRead;

  useEffect(() => {
    if (count > 0) mutate();
  }, [count, mutate]);

  return (
    <Stack spacing={1.5}>
      {messages.isError && (
        <Alert severity="error">
          {messages.error instanceof Error ? messages.error.message : String(messages.error)}
        </Alert>
      )}
      {messages.isSuccess && count === 0 && (
        <Typography color="text.secondary">{t("chat.empty")}</Typography>
      )}
      <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, display: "grid", gap: 1 }}>
        {(messages.data ?? []).map((message) => (
          <Bubble key={message.id} message={message} side={scope.side} />
        ))}
      </Box>
      {compose && <ChatComposer scope={scope} />}
    </Stack>
  );
}
