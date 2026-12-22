import AttachFileIcon from "@mui/icons-material/AttachFile";
import DoneAllIcon from "@mui/icons-material/DoneAll";
import SendIcon from "@mui/icons-material/Send";
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  Link,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError } from "../../api/client";
import { FilePreviewDialog, type PreviewFileTarget } from "../../components/FilePreviewDialog";
import { TOKENS } from "../../theme";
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
const URL_PATTERN = /(https?:\/\/[^\s]+)/g;

function renderMessageBody(body: string) {
  const parts = body.split(URL_PATTERN);
  if (parts.length === 1) return body;
  return parts.map((part, index) =>
    index % 2 === 1 ? (
      <Link
        key={`${index}-${part}`}
        href={part}
        target="_blank"
        rel="noopener noreferrer"
        underline="hover"
        sx={{ fontWeight: 500, wordBreak: "break-all" }}
      >
        {part}
      </Link>
    ) : (
      part
    ),
  );
}

function Bubble({
  message,
  side,
  onPreview,
}: {
  message: ChatMessage;
  side: ChatScope["side"];
  onPreview: (target: PreviewFileTarget) => void;
}) {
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
          minWidth: { xs: 140, sm: 170 },
          maxWidth: { xs: "88%", sm: "76%" },
          px: 1.5,
          py: 1,
          borderRadius: alignRight ? "14px 14px 3px 14px" : "14px 14px 14px 3px",
          border: 1,
          borderColor: emergency
            ? TOKENS.error
            : announcement
              ? "#eab308"
              : alignRight
                ? "#bae6fd"
                : TOKENS.divider,
          borderLeft: emergency
            ? `4px solid ${TOKENS.error}`
            : announcement
              ? `4px solid ${TOKENS.warning}`
              : undefined,
          bgcolor: emergency
            ? "#fff5f5"
            : announcement
              ? "#fefce8"
              : alignRight
                ? "#e0f2fe"
                : "#ffffff",
          boxShadow: "0 1px 2px rgba(15, 23, 42, 0.08)",
        }}
      >
        {(!alignRight ||
          (message.shipmentNumber && side === "driver") ||
          emergency ||
          announcement) && (
          <Stack
            direction="row"
            spacing={0.75}
            sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.25 }}
          >
            {(!alignRight || (message.shipmentNumber && side === "driver")) && (
              <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                {message.senderName}
                {message.shipmentNumber && side === "driver" ? ` · ${message.shipmentNumber}` : ""}
              </Typography>
            )}
            {emergency && <Chip size="small" color="error" label={t("chat.emergency")} />}
            {announcement && <Chip size="small" color="warning" label={t("chat.announcement")} />}
          </Stack>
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
                {renderMessageBody(message.body)}
              </Typography>
            )}
            {message.fileName && (
              <Link
                component="button"
                type="button"
                onClick={() =>
                  onPreview({
                    path: fileUrl(message.id),
                    title: message.fileName ?? t("chat.fileOnly"),
                    fallbackName: message.fileName ?? undefined,
                  })
                }
              >
                {message.fileType === "application/pdf" ? t("chat.openPdf") : t("chat.openPhoto")}
              </Link>
            )}
          </>
        )}
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{
            alignItems: "center",
            justifyContent: "space-between",
            flexWrap: "wrap",
            mt: 0.5,
          }}
        >
          <Stack direction="row" spacing={0.5} sx={{ alignItems: "center" }}>
            {message.editable && !editing && (
              <Button
                size="small"
                sx={{ minWidth: 0, px: 0.75, py: 0 }}
                onClick={() => setEditing(true)}
              >
                {t("chat.edit")}
              </Button>
            )}
            {message.mine && !message.retracted && message.kind === "MESSAGE" && (
              <Button
                size="small"
                color="error"
                sx={{ minWidth: 0, px: 0.75, py: 0 }}
                disabled={retract.isPending}
                onClick={() => retract.mutate(message.id)}
              >
                {t("chat.retract")}
              </Button>
            )}
          </Stack>
          <Stack
            direction="row"
            spacing={0.5}
            sx={{ alignItems: "center", ml: "auto", fontVariantNumeric: "tabular-nums" }}
          >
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
            <Typography variant="caption" color="text.secondary">
              {formatDateTime(message.createdAt)}
            </Typography>
            {message.mine && message.seen && (
              <Stack
                direction="row"
                spacing={0.25}
                sx={{ alignItems: "center", color: TOKENS.primary.main }}
              >
                <DoneAllIcon sx={{ fontSize: 14 }} aria-hidden="true" />
                <Typography variant="caption" sx={{ fontWeight: 600 }}>
                  {t("chat.seen")}
                </Typography>
              </Stack>
            )}
          </Stack>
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
    <Stack
      spacing={1}
      sx={{ p: 1.5, bgcolor: TOKENS.dialog.band, borderTop: `1px solid ${TOKENS.divider}` }}
    >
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
        <IconButton
          aria-label={t("chat.attach")}
          onClick={() => input.current?.click()}
          sx={{ bgcolor: "#ffffff", border: `1px solid ${TOKENS.divider}` }}
        >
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
          sx={{ bgcolor: "#ffffff" }}
          slotProps={{ htmlInput: { maxLength: 2000, "aria-label": t("chat.placeholder") } }}
        />
        <IconButton
          color="primary"
          aria-label={t("chat.send")}
          disabled={send.isPending || (!text.trim() && !file)}
          onClick={submit}
          sx={{
            bgcolor: text.trim() || file ? TOKENS.primary.main : "#ffffff",
            color: text.trim() || file ? "#ffffff" : "text.disabled",
            border: `1px solid ${text.trim() || file ? TOKENS.primary.dark : TOKENS.divider}`,
            boxShadow: text.trim() || file ? TOKENS.depth.raised : undefined,
            "&:hover": {
              bgcolor: text.trim() || file ? TOKENS.primary.hover : "#ffffff",
            },
          }}
        >
          <SendIcon />
        </IconButton>
      </Stack>
    </Stack>
  );
}

/** Mesaj akışı + yazma kutusu; WhatsApp benzeri çerçeveli görünüm ve otomatik okundu. */
export function ChatThread({ scope, compose = true }: { scope: ChatScope; compose?: boolean }) {
  const { t } = useTranslation();
  const messages = useMessages(scope);
  const markRead = useMarkChatRead(scope);
  const [preview, setPreview] = useState<PreviewFileTarget | null>(null);
  const count = messages.data?.length ?? 0;
  const { mutate } = markRead;

  useEffect(() => {
    if (count > 0) mutate();
  }, [count, mutate]);

  return (
    <Paper
      variant="outlined"
      sx={{
        borderRadius: 2,
        borderColor: TOKENS.divider,
        boxShadow: TOKENS.box.shadow,
        overflow: "hidden",
        bgcolor: "#eef2f7",
      }}
    >
      <Box
        sx={{
          p: 1.5,
          minHeight: 160,
          maxHeight: { xs: 420, md: 500 },
          overflowY: "auto",
        }}
      >
        {messages.isError && (
          <Alert severity="error" sx={{ mb: 1.5 }}>
            {messages.error instanceof Error ? messages.error.message : String(messages.error)}
          </Alert>
        )}
        {messages.isSuccess && count === 0 && (
          <Typography color="text.secondary" sx={{ textAlign: "center", py: 3 }}>
            {t("chat.empty")}
          </Typography>
        )}
        <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, display: "grid", gap: 1 }}>
          {(messages.data ?? []).map((message) => (
            <Bubble key={message.id} message={message} side={scope.side} onPreview={setPreview} />
          ))}
        </Box>
      </Box>
      {compose && <ChatComposer scope={scope} />}
      <FilePreviewDialog file={preview} onClose={() => setPreview(null)} />
    </Paper>
  );
}
