package com.practice.goodmeet.modules.participant.infrastructure.persistence;

import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataParticipantRepository extends JpaRepository<ParticipantEntity, UUID> {

  Optional<ParticipantEntity> findByMeetingIdAndUserId(UUID meetingId, UUID userId);

  List<ParticipantEntity> findByUserIdAndRole(UUID userId, ParticipantRole role);
}
