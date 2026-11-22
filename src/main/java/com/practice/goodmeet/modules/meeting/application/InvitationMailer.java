package com.practice.goodmeet.modules.meeting.application;

import java.time.Instant;

public interface InvitationMailer {

  void send(
      String email,
      String title,
      String publicCode,
      Instant scheduledStartAt,
      Instant scheduledEndAt);
}
