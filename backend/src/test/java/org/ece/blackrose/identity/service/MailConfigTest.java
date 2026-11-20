package org.ece.blackrose.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.identity.security.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class MailConfigTest {

  @Configuration
  @EnableConfigurationProperties(SecurityProperties.class)
  static class Smtp {
    @Bean
    CapturingSender javaMailSender() {
      return new CapturingSender();
    }
  }

  /** Gönderilen MIME iletilerini saklar; ağa çıkmaz. */
  static class CapturingSender extends JavaMailSenderImpl {
    final List<MimeMessage> sent = new ArrayList<>();
    boolean fail;

    @Override
    public void send(MimeMessage mimeMessage) {
      if (fail) {
        throw new MailSendException("bağlantı yok");
      }
      try {
        mimeMessage.saveChanges();
      } catch (jakarta.mail.MessagingException ex) {
        throw new IllegalStateException(ex);
      }
      sent.add(mimeMessage);
    }
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Smtp.class, MailConfig.class)
          .withPropertyValues(
              "app.security.jwt-secret=0123456789abcdef0123456789abcdef",
              "app.security.totp-key=0123456789abcdef0123456789abcdef",
              "app.security.mail-from=Firma <noreply@firma.example>");

  @Test
  void bulkMailAnahtariVarsaSmtpTanimliOlsaBileBulkMailKullanilir() {
    runner
        .withPropertyValues(
            "spring.mail.host=smtp.firma.example", "app.mail.bulkmail.api-key=sk_live_x")
        .run(
            context -> {
              assertThat(context).hasSingleBean(AccountMailer.class);
              assertThat(context).hasSingleBean(BulkMailClient.class);
              assertThat(context).hasBean("bulkMailAccountMailer");
              assertThat(context.getBean(BulkMailClient.class).from())
                  .isEqualTo("Firma <noreply@firma.example>");
            });
  }

  @Test
  void anahtarYoksaSmtpKullanilir() {
    runner
        .withPropertyValues("spring.mail.host=smtp.firma.example")
        .run(
            context -> {
              assertThat(context).hasSingleBean(AccountMailer.class);
              assertThat(context).hasBean("smtpAccountMailer");
              assertThat(context).doesNotHaveBean(BulkMailClient.class);
            });
  }

  @Test
  void smtpTeklifPdfiniEkOlarakGonderir() {
    runner
        .withPropertyValues("spring.mail.host=smtp.firma.example")
        .run(
            context -> {
              CapturingSender sender = context.getBean(CapturingSender.class);
              boolean sent =
                  context
                      .getBean(AccountMailer.class)
                      .sendNoticeWithAttachment(
                          "alici@musteri.example",
                          "Teklif T-1",
                          "Ekte teklifimiz.",
                          new AccountMailer.Attachment(
                              "T-1-v1.pdf", "application/pdf", "%PDF-1.4".getBytes()));
              assertThat(sent).isTrue();
              MimeMessage message = sender.sent.get(0);
              assertThat(message.getSubject()).isEqualTo("Teklif T-1");
              assertThat(message.getAllRecipients()[0].toString())
                  .isEqualTo("alici@musteri.example");
              MimeMultipart multipart = (MimeMultipart) message.getContent();
              boolean attached = false;
              for (int i = 0; i < multipart.getCount(); i++) {
                if ("T-1-v1.pdf".equals(multipart.getBodyPart(i).getFileName())) {
                  attached = true;
                }
              }
              assertThat(attached).isTrue();
            });
  }

  @Test
  void smtpGonderimHatasindaEkliPostaYanlisDoner() {
    runner
        .withPropertyValues("spring.mail.host=smtp.firma.example")
        .run(
            context -> {
              context.getBean(CapturingSender.class).fail = true;
              assertThat(
                      context
                          .getBean(AccountMailer.class)
                          .sendNoticeWithAttachment(
                              "alici@musteri.example",
                              "Teklif",
                              "Metin",
                              new AccountMailer.Attachment(
                                  "a.pdf", "application/pdf", new byte[] {1})))
                  .isFalse();
            });
  }

  @Test
  void ekDesteklemeyenGondericiGondermedenYanlisDoner() {
    AccountMailer plain =
        new AccountMailer() {
          @Override
          public void sendInvite(String email, String link) {}

          @Override
          public void sendPasswordReset(String email, String link) {}
        };
    assertThat(
            plain.sendNoticeWithAttachment(
                "a@b.example",
                "s",
                "t",
                new AccountMailer.Attachment("a.pdf", "application/pdf", new byte[] {1})))
        .isFalse();
  }

  @Test
  void ikisiDeYoksaUretimdeGondericiYoktur() {
    runner.run(context -> assertThat(context).doesNotHaveBean(AccountMailer.class));
  }
}
