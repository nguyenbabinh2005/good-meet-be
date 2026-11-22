package com.practice.goodmeet.modules.meeting.infrastructure.mail;

import com.practice.goodmeet.modules.meeting.application.InvitationMailer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
class SmtpInvitationMailer implements InvitationMailer {

  private static final Logger LOGGER = LoggerFactory.getLogger(SmtpInvitationMailer.class);

  private final ObjectProvider<JavaMailSender> mailSender;
  private final InvitationMailProperties properties;

  SmtpInvitationMailer(
      ObjectProvider<JavaMailSender> mailSender, InvitationMailProperties properties) {
    this.mailSender = mailSender;
    this.properties = properties;
  }

  @Override
  @Async
  public void send(
      String email,
      String title,
      String publicCode,
      Instant scheduledStartAt,
      Instant scheduledEndAt) {
    JavaMailSender sender = mailSender.getIfAvailable();
    if (sender == null || properties.from() == null || properties.from().isBlank()) {
      LOGGER.info("Mail is not configured, invitation email to {} was not sent", email);
      return;
    }
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.from());
    message.setTo(email);
    message.setSubject("Lời mời tham gia cuộc họp: " + title);
    message.setText(body(title, publicCode, scheduledStartAt, scheduledEndAt));
    try {
      sender.send(message);
    } catch (MailException exception) {
      LOGGER.warn("Could not send invitation email to {}: {}", email, exception.getMessage());
    }
  }

  private String body(
      String title, String publicCode, Instant scheduledStartAt, Instant scheduledEndAt) {
    StringBuilder text = new StringBuilder();
    text.append("Bạn được mời tham gia cuộc họp \"").append(title).append("\".\n\n");
    if (scheduledStartAt != null && scheduledEndAt != null) {
      DateTimeFormatter formatter =
          DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
              .withZone(ZoneId.of(properties.timeZone()));
      text.append("Thời gian: từ ")
          .append(formatter.format(scheduledStartAt))
          .append(" đến ")
          .append(formatter.format(scheduledEndAt))
          .append(" (")
          .append(properties.timeZone())
          .append(")\n");
    } else {
      text.append("Thời gian: cuộc họp diễn ra ngay, bạn có thể tham gia bất cứ lúc nào.\n");
    }
    text.append("Mã cuộc họp: ").append(publicCode).append("\n");
    text.append("Liên kết tham gia: ").append(link(publicCode)).append("\n");
    return text.toString();
  }

  private String link(String publicCode) {
    String base = properties.meetingBaseUrl();
    return base.endsWith("/") ? base + publicCode : base + "/" + publicCode;
  }
}
