package com.practice.goodmeet.modules.summary.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingMinutesRepository {

  MeetingMinutes save(MeetingMinutes minutes);

  boolean existsBySession(UUID sessionId);

  Optional<MeetingMinutes> findLatestCompleted(UUID meetingId);

  List<MeetingMinutes> findByMeeting(UUID meetingId);
}
