import { zodResolver } from "@hookform/resolvers/zod";
import { Alert, Button, Stack, TextField } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { z } from "zod";
import { apiRequest } from "../api/client";
import { useAuthStore } from "../auth/authStore";
import { CenteredCard } from "../components/CenteredCard";
import { ErrorState } from "../components/ErrorState";

/**
 * DA 3.14: yönetici "ilk girişte değiştir" dediyse giriş sonrası tek açık ekran. Şifre değişince
 * sunucu tüm oturumları düşürür; kullanıcı yeni şifresiyle yeniden giriş yapar, uçlar o zaman açılır.
 */
export function ForcedPasswordChangePage() {
  const { t } = useTranslation();
  const endSession = useAuthStore((state) => state.endSession);
  const logout = useAuthStore((state) => state.logout);

  const schema = z
    .object({
      currentPassword: z.string().min(1, t("common.required")),
      newPassword: z.string().min(1, t("common.required")),
      confirm: z.string(),
    })
    .refine((values) => values.newPassword === values.confirm, {
      message: t("setPassword.mismatch"),
      path: ["confirm"],
    });
  type FormValues = z.infer<typeof schema>;

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(schema) });

  const change = useMutation({
    mutationFn: ({ currentPassword, newPassword }: FormValues) =>
      apiRequest("POST", "/auth/password", { currentPassword, newPassword }),
    // Sunucu tüm oturumları düşürdü; koruma girişe yönlendirir, giriş ekranı notu gösterir.
    onSuccess: () => endSession("passwordChanged"),
  });

  return (
    <CenteredCard title={t("login.mustChange.title")}>
      <Stack
        component="form"
        spacing={2}
        noValidate
        onSubmit={handleSubmit((values) => change.mutate(values))}
      >
        <Alert severity="info">{t("login.mustChange.info")}</Alert>
        {change.isError && <ErrorState error={change.error} />}
        <TextField
          label={t("login.mustChange.currentPassword")}
          type="password"
          autoComplete="current-password"
          error={!!errors.currentPassword}
          helperText={errors.currentPassword?.message}
          {...register("currentPassword")}
        />
        <TextField
          label={t("setPassword.newPassword")}
          type="password"
          autoComplete="new-password"
          error={!!errors.newPassword}
          helperText={errors.newPassword?.message ?? t("setPassword.hint")}
          {...register("newPassword")}
        />
        <TextField
          label={t("setPassword.confirm")}
          type="password"
          autoComplete="new-password"
          error={!!errors.confirm}
          helperText={errors.confirm?.message}
          {...register("confirm")}
        />
        <Button type="submit" variant="contained" size="large" disabled={change.isPending}>
          {t("login.mustChange.submit")}
        </Button>
        <Button onClick={() => void logout()}>{t("login.mustChange.logout")}</Button>
      </Stack>
    </CenteredCard>
  );
}
