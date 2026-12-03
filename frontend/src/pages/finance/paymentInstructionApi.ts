import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../api/client";

export type InstructionSourceType =
  "ADVANCE_REQUEST" | "DRIVER_EXPENSE" | "PAYMENT_REQUEST" | "RISK_LIMIT";
export type InstructionStatus =
  "PENDING" | "AWAITING_APPROVAL" | "APPROVED" | "INSTRUCTED" | "COMPLETED" | "REJECTED";

/** Şema `PaymentInstructionLine`; IBAN ön izlemede maskelidir. */
export interface PaymentInstructionLine {
  sourceType: InstructionSourceType;
  sourceId: string;
  payeeName: string | null;
  holder: string | null;
  iban: string | null;
  amount: number;
  currency: string;
  description: string | null;
  referenceNo: string | null;
  requestedOn: string | null;
  dueDate: string | null;
  status: InstructionStatus;
  self: boolean;
}

/** Şema `PaymentInstructionBatch`. */
export interface PaymentInstructionBatch {
  companyId: string;
  bankAccountId: string;
  bankAccountName: string | null;
  bankName: string | null;
  debitIban: string | null;
  currency: string;
  from: string | null;
  to: string | null;
  lines: PaymentInstructionLine[];
  total: number;
  missingIbanCount: number;
}

export function instructionQuery(bankAccountId: string, from: string, to: string) {
  const params = new URLSearchParams({ bankAccountId });
  if (from) params.set("from", from);
  if (to) params.set("to", to);
  return params;
}

export function usePaymentInstructions(bankAccountId: string, from: string, to: string) {
  return useQuery({
    queryKey: ["finance", "payment-instructions", bankAccountId, from, to],
    queryFn: () =>
      apiGet<PaymentInstructionBatch>(
        `/finance/payment-instructions?${instructionQuery(bankAccountId, from, to)}`,
      ),
    enabled: bankAccountId !== "",
  });
}
