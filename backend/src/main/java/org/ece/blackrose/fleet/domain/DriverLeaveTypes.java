package org.ece.blackrose.fleet.domain;

import java.util.EnumSet;
import java.util.Set;

/** Sürücü izin talebi türleri (P4b-B2b). Kanal avans talebiyle ortak ({@code AdvanceChannel}). */
public final class DriverLeaveTypes {

  private DriverLeaveTypes() {}

  /** Ücretli/ücretsiz; kesinti (9.28) DA-9'da bu alandan beslenir. */
  public enum LeaveType {
    PAID,
    UNPAID
  }

  /** Talep durumu; {@link #ACTIVE} çakışma denetiminde sayılan durumlar. */
  public enum LeaveStatus {
    SUBMITTED,
    APPROVED,
    REJECTED,
    CANCELLED;

    public static final Set<LeaveStatus> ACTIVE = EnumSet.of(SUBMITTED, APPROVED);
  }
}
