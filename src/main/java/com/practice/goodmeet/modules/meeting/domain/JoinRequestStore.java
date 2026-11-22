package com.practice.goodmeet.modules.meeting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JoinRequestStore {

  JoinRequest save(JoinRequest request);

  Optional<JoinRequest> findById(UUID id);

  List<JoinRequest> findByMeeting(UUID meetingId);

  void deleteById(UUID id);
}
