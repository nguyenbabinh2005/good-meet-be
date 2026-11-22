package com.practice.goodmeet.modules.summary.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataMeetingMinutesRepository extends JpaRepository<MeetingMinutesEntity, UUID> {

  boolean existsBySessionId(UUID sessionId);

  Optional<MeetingMinutesEntity> findFirstByMeetingIdAndStatusOrderByCreatedAtDesc(
      UUID meetingId, String status);

  List<MeetingMinutesEntity> findByMeetingIdOrderByCreatedAtDesc(UUID meetingId);
}
