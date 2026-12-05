import { zodResolver } from "@hookform/resolvers/zod";
import {
  Alert,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  TextField,
} from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { Controller, useForm } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { z } from "zod";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { User } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

/** Uç gövdesi `SetUserPasswordRequest` (DA 3.14). */
interface SetUserPasswordBody {
  newPassword: string;
  mustChangePassword: boolean;
}

/**
 * DA 3.14: yönetici kullanıcıya şifre tanımlar ya da sıfırlar. Parola kuralı sunucuda denetlenir
 * (`PASSWORD_POLICY`); kapsam, patron ve kendi hesabı kuralları da sunucudadır.
 */
export function UserPasswordDialog({
  user,
  onClose,
  onSaved,
}: {
  user: User;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const schema = z
    .object({
      newPassword: z.string().min(1, t("common.required")),
      confirm: z.string(),
      mustChangePassword: z.boolean(),
    })
    .refine((values) => values.newPassword === values.confirm, {
      message: t("setPassword.mismatch"),
      path: ["confirm"],
    });
  type FormValues = z.infer<typeof schema>;

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { newPassword: "", confirm: "", mustChangePassword: true },
  });

  const save = useMutation({
    mutationFn: ({ newPassword, mustChangePassword }: FormValues) =>
      apiRequest("PUT", `/identity/users/${user.id}/password`, {
        newPassword,
        mustChangePassword,
      } satisfies SetUserPasswordBody),
    onSuccess: onSaved,
  });

  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose}>
      <DialogTitle>{t("users.setPasswordTitle", { email: user.email })}</DialogTitle>
      <form noValidate onSubmit={handleSubmit((values) => save.mutate(values))}>
        <DialogContent>
          <FieldGrid>
            <Alert severity="info">{t("users.setPasswordInfo")}</Alert>
            {save.isError && <ErrorState error={save.error} />}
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
            <Controller
              name="mustChangePassword"
              control={control}
              render={({ field }) => (
                <FormControlLabel
                  label={t("users.mustChangeOption")}
                  control={
                    <Checkbox
                      checked={field.value}
                      onChange={(event) => field.onChange(event.target.checked)}
                    />
                  }
                />
              )}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
