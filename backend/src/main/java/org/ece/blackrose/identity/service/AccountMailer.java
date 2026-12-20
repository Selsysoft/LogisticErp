package org.ece.blackrose.identity.service;

public interface AccountMailer {

  /**
   * Toplu açılan şoför hesaplarının e-posta sütunundaki yer tutucu alan adı (RFC 2606 ".invalid",
   * hiçbir yere teslim edilmez). Bu adreslere posta gönderilmez (sofor.md SFR-F12-003).
   */
  String PLACEHOLDER_DOMAIN = "@sofor.invalid";

  static boolean deliverable(String email) {
    return email != null && !email.toLowerCase(java.util.Locale.ROOT).endsWith(PLACEHOLDER_DOMAIN);
  }

  void sendInvite(String email, String link);

  void sendPasswordReset(String email, String link);

  /** Abonelik bildirimleri. Gönderim hatası iş akışını durdurmaz. */
  default void sendNotice(String email, String subject, String text) {}

  /**
   * Düz metin ve HTML birlikte gönderilir; HTML göstermeyen istemci metni okur. HTML'i
   * desteklemeyen gerçekleme yalnız metni gönderir.
   */
  default void sendNotice(String email, String subject, String text, String html) {
    sendNotice(email, subject, text);
  }

  /** E-posta eki (ör. teklif PDF'i). */
  record Attachment(String fileName, String contentType, byte[] content) {}

  /**
   * Ekli bildirim. Ek desteklemeyen gerçekleme hiçbir şey göndermeden {@code false} döner; ekin
   * düşürülüp yalnız metnin gitmesi alıcıyı yanıltır.
   *
   * @return ileti gönderim için sağlayıcıya verildiyse {@code true}
   */
  default boolean sendNoticeWithAttachment(
      String email, String subject, String text, Attachment attachment) {
    return false;
  }
}
