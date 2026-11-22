package com.practice.goodmeet.modules.participant.domain;

import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository {

  Participant save(Participant participant);

  Optional<Participant> findById(UUID id);

  Optional<Participant> findByMeetingAndUser(UUID meetingId, UUID userId);

  List<UUID> findMeetingIdsByUserAndRole(UUID userId, ParticipantRole role);
}
