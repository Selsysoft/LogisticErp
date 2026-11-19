package org.ece.blackrose.tenant.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Kurulum yeniden denemesi (DA 0.9). Göç sahip davetinden önce düştüyse sahip burada verilir; sahip
 * zaten varsa alanlar boş bırakılır.
 */
public record RetryProvisioningRequest(
    @Email @Size(max = 254) String ownerEmail, @Size(max = 200) String ownerFullName) {}
