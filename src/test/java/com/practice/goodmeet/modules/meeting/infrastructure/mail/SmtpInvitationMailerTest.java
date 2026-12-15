package com.practice.goodmeet.modules.meeting.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpInvitationMailerTest {

  private static final Instant START = Instant.parse("2026-02-01T02:00:00Z");
  private static final Instant END = Instant.parse("2026-02-01T03:30:00Z");

  private final JavaMailSender sender = mock(JavaMailSender.class);
  private final ObjectProvider<JavaMailSender> provider = providerOf(sender);

  @SuppressWarnings("unchecked")
  private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
    ObjectProvider<JavaMailSender> provider = (ObjectProvider<JavaMailSender>) mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(sender);
    return provider;
  }

  @BeforeEach
  void setUp() {
    when(provider.getIfAvailable()).thenReturn(sender);
  }

  private SmtpInvitationMailer mailer(String from, String baseUrl, String timeZone) {
    return new SmtpInvitationMailer(provider, new InvitationMailProperties(from, baseUrl, timeZone));
  }

  private SmtpInvitationMailer defaultMailer() {
    return mailer("host@example.com", "http://localhost:5173/meetings/", "Asia/Ho_Chi_Minh");
  }

  private SimpleMailMessage sentMessage() {
    ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(captor.capture());
    return captor.getValue();
  }

  @Test
  void sendDoesNothingWhenNoMailSenderIsAvailable() {
    when(provider.getIfAvailable()).thenReturn(null);

    defaultMailer().send("a@x.com", "Họp", "gm-abcd-efgh", START, END);

    verifyNoInteractions(sender);
  }

  @Test
  void sendDoesNothingWhenSenderAddressIsNull() {
    mailer(null, "http://localhost:5173/meetings/", "UTC")
        .send("a@x.com", "Họp", "gm-abcd-efgh", START, END);

    verifyNoInteractions(sender);
  }

  @Test
  void sendDoesNothingWhenSenderAddressIsBlank() {
    mailer("  ", "http://localhost:5173/meetings/", "UTC")
        .send("a@x.com", "Họp", "gm-abcd-efgh", START, END);

    verifyNoInteractions(sender);
  }

  @Test
  void sendAddressesMessageFromConfiguredSenderToInvitee() {
    defaultMailer().send("a@x.com", "Họp tuần", "gm-abcd-efgh", START, END);

    SimpleMailMessage message = sentMessage();
    assertThat(message.getFrom()).isEqualTo("host@example.com");
    assertThat(message.getTo()).containsExactly("a@x.com");
    assertThat(message.getSubject()).isEqualTo("Lời mời tham gia cuộc họp: Họp tuần");
  }

  @Test
  void sendDescribesScheduledMeetingInConfiguredTimeZone() {
    defaultMailer().send("a@x.com", "Họp tuần", "gm-abcd-efgh", START, END);

    assertThat(sentMessage().getText())
        .isEqualTo(
            "Bạn được mời tham gia cuộc họp \"Họp tuần\".\n\n"
                + "Thời gian: từ 09:00 01/02/2026 đến 10:30 01/02/2026 (Asia/Ho_Chi_Minh)\n"
                + "Mã cuộc họp: gm-abcd-efgh\n"
                + "Liên kết tham gia: http://localhost:5173/meetings/gm-abcd-efgh\n");
  }

  @Test
  void sendUsesOtherTimeZoneWhenConfigured() {
    mailer("host@example.com", "http://localhost:5173/meetings/", "UTC")
        .send("a@x.com", "Họp", "gm-abcd-efgh", START, END);

    assertThat(sentMessage().getText())
        .contains("Thời gian: từ 02:00 01/02/2026 đến 03:30 01/02/2026 (UTC)");
  }

  @Test
  void sendDescribesInstantMeetingWithoutSchedule() {
    defaultMailer().send("a@x.com", "Họp nhanh", "gm-abcd-efgh", null, null);

    assertThat(sentMessage().getText())
        .isEqualTo(
            "Bạn được mời tham gia cuộc họp \"Họp nhanh\".\n\n"
                + "Thời gian: cuộc họp diễn ra ngay, bạn có thể tham gia bất cứ lúc nào.\n"
                + "Mã cuộc họp: gm-abcd-efgh\n"
                + "Liên kết tham gia: http://localhost:5173/meetings/gm-abcd-efgh\n");
  }

  @Test
  void sendTreatsPartialScheduleAsInstantMeeting() {
    defaultMailer().send("a@x.com", "Họp", "gm-abcd-efgh", START, null);

    assertThat(sentMessage().getText())
        .contains("Thời gian: cuộc họp diễn ra ngay, bạn có thể tham gia bất cứ lúc nào.");
  }

  @Test
  void sendAddsSlashBetweenBaseUrlAndCodeWhenMissing() {
    mailer("host@example.com", "https://meet.example.com/meetings", "UTC")
        .send("a@x.com", "Họp", "gm-abcd-efgh", null, null);

    assertThat(sentMessage().getText())
        .contains("Liên kết tham gia: https://meet.example.com/meetings/gm-abcd-efgh\n");
  }

  @Test
  void sendDoesNotDuplicateSlashWhenBaseUrlEndsWithSlash() {
    mailer("host@example.com", "https://meet.example.com/meetings/", "UTC")
        .send("a@x.com", "Họp", "gm-abcd-efgh", null, null);

    assertThat(sentMessage().getText())
        .contains("Liên kết tham gia: https://meet.example.com/meetings/gm-abcd-efgh\n");
  }

  @Test
  void sendSwallowsMailFailures() {
    doThrow(new MailSendException("smtp down")).when(sender).send(any(SimpleMailMessage.class));

    assertThatCode(() -> defaultMailer().send("a@x.com", "Họp", "gm-abcd-efgh", START, END))
        .doesNotThrowAnyException();
  }
}
