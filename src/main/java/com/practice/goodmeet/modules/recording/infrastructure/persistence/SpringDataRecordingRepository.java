package com.practice.goodmeet.modules.recording.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataRecordingRepository extends JpaRepository<RecordingEntity, UUID> {

  Optional<RecordingEntity> findByEgressId(String egressId);

  List<RecordingEntity> findByMeetingIdAndStatus(UUID meetingId, String status);

  List<RecordingEntity> findByMeetingIdOrderByStartedAtDesc(UUID meetingId);
}
