package com.practice.goodmeet.modules.recording.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecordingRepository {

  Recording save(Recording recording);

  Optional<Recording> findByEgressId(String egressId);

  List<Recording> findActive(UUID meetingId);

  List<Recording> findByMeeting(UUID meetingId);
}
