package com.practice.goodmeet.modules.meeting.infrastructure.persistence;

import com.practice.goodmeet.modules.meeting.domain.MeetingSession;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface SpringDataSessionRepository extends JpaRepository<SessionEntity, UUID> {

  Optional<SessionEntity> findByMeetingIdAndStatus(UUID meetingId, MeetingSession.Status status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<SessionEntity> findForUpdateByMeetingIdAndStatus(
      UUID meetingId, MeetingSession.Status status);
}
