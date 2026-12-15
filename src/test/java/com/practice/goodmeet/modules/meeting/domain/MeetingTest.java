package com.practice.goodmeet.modules.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class MeetingTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant START = Instant.parse("2026-02-01T09:00:00Z");
  private static final Instant END = Instant.parse("2026-02-01T10:00:00Z");

  @Test
  void instantMeetingIsActiveWithoutSchedule() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp nhanh", NOW);

    assertThat(meeting.status()).isEqualTo(MeetingStatus.ACTIVE);
    assertThat(meeting.scheduledStartAt()).isNull();
    assertThat(meeting.scheduledEndAt()).isNull();
    assertThat(meeting.createdAt()).isEqualTo(NOW);
  }

  @Test
  void scheduledMeetingKeepsSchedule() {
    Meeting meeting = Meeting.scheduled("gm-abcd-efgh", "Họp tuần", START, END, NOW);

    assertThat(meeting.status()).isEqualTo(MeetingStatus.SCHEDULED);
    assertThat(meeting.scheduledStartAt()).isEqualTo(START);
    assertThat(meeting.scheduledEndAt()).isEqualTo(END);
  }

  @Test
  void createStripsTitleAndDerivesMediaRoomIdFromId() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "  Họp  ", NOW);

    assertThat(meeting.title()).isEqualTo("Họp");
    assertThat(meeting.mediaRoomId()).isEqualTo("meeting-" + meeting.id());
    assertThat(meeting.publicCode()).isEqualTo("gm-abcd-efgh");
  }

  @Test
  void createStartsWithAllFlagsDisabled() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW);

    assertThat(meeting.captionsEnabled()).isFalse();
    assertThat(meeting.notesEnabled()).isFalse();
    assertThat(meeting.assistantEnabled()).isFalse();
  }

  @Test
  void startedChangesOnlyStatus() {
    Meeting scheduled = Meeting.scheduled("gm-abcd-efgh", "Họp", START, END, NOW);

    Meeting started = scheduled.started();

    assertThat(started.status()).isEqualTo(MeetingStatus.ACTIVE);
    assertThat(started.id()).isEqualTo(scheduled.id());
    assertThat(started.scheduledStartAt()).isEqualTo(START);
    assertThat(started.scheduledEndAt()).isEqualTo(END);
    assertThat(started.mediaRoomId()).isEqualTo(scheduled.mediaRoomId());
  }

  @Test
  void endedChangesStatusToEnded() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW);

    assertThat(meeting.ended().status()).isEqualTo(MeetingStatus.ENDED);
  }

  @Test
  void cancelledChangesStatusToCancelled() {
    Meeting meeting = Meeting.scheduled("gm-abcd-efgh", "Họp", START, END, NOW);

    assertThat(meeting.cancelled().status()).isEqualTo(MeetingStatus.CANCELLED);
  }

  @Test
  void rescheduledChangesTimesAndKeepsStatus() {
    Meeting meeting = Meeting.scheduled("gm-abcd-efgh", "Họp", START, END, NOW);
    Instant newStart = START.plusSeconds(86400);
    Instant newEnd = END.plusSeconds(86400);

    Meeting rescheduled = meeting.rescheduled(newStart, newEnd);

    assertThat(rescheduled.status()).isEqualTo(MeetingStatus.SCHEDULED);
    assertThat(rescheduled.scheduledStartAt()).isEqualTo(newStart);
    assertThat(rescheduled.scheduledEndAt()).isEqualTo(newEnd);
    assertThat(rescheduled.id()).isEqualTo(meeting.id());
  }

  @Test
  void isClosedOnlyForEndedAndCancelled() {
    Meeting meeting = Meeting.scheduled("gm-abcd-efgh", "Họp", START, END, NOW);

    assertThat(meeting.isClosed()).isFalse();
    assertThat(meeting.started().isClosed()).isFalse();
    assertThat(meeting.ended().isClosed()).isTrue();
    assertThat(meeting.cancelled().isClosed()).isTrue();
  }

  @Test
  void withSettingsIgnoresNullValues() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW).withSettings(true, true, true);

    Meeting updated = meeting.withSettings(null, null, null);

    assertThat(updated).isEqualTo(meeting);
  }

  @Test
  void withSettingsChangesOnlyProvidedFlags() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW);

    Meeting updated = meeting.withSettings(null, true, null);

    assertThat(updated.captionsEnabled()).isFalse();
    assertThat(updated.notesEnabled()).isTrue();
    assertThat(updated.assistantEnabled()).isFalse();
  }

  @Test
  void withSettingsCanTurnFlagsOff() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW).withSettings(true, true, true);

    Meeting updated = meeting.withSettings(false, null, false);

    assertThat(updated.captionsEnabled()).isFalse();
    assertThat(updated.notesEnabled()).isTrue();
    assertThat(updated.assistantEnabled()).isFalse();
  }

  @Test
  void withSettingsKeepsIdentityFields() {
    Meeting meeting = Meeting.instant("gm-abcd-efgh", "Họp", NOW);

    Meeting updated = meeting.withSettings(true, true, true);

    assertThat(updated.id()).isEqualTo(meeting.id());
    assertThat(updated.publicCode()).isEqualTo(meeting.publicCode());
    assertThat(updated.mediaRoomId()).isEqualTo(meeting.mediaRoomId());
    assertThat(updated.status()).isEqualTo(meeting.status());
    assertThat(updated.createdAt()).isEqualTo(meeting.createdAt());
  }
}
