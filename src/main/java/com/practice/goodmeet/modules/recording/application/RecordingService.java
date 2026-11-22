package com.practice.goodmeet.modules.recording.application;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.recording.domain.Recording;
import com.practice.goodmeet.modules.recording.domain.RecordingRepository;
import com.practice.goodmeet.modules.recording.domain.RecordingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RecordingService {

  public record RecordingView(
      UUID id,
      UUID startedByParticipantId,
      RecordingStatus status,
      String fileLocation,
      String filePath,
      Instant startedAt,
      Instant endedAt) {}

  private final RecordingRepository recordingRepository;
  private final EgressGateway egressGateway;
  private final RecordingStorage recordingStorage;
  private final MeetingLookup meetingLookup;
  private final ParticipantDirectory participantDirectory;
  private final Clock clock;

  RecordingService(
      RecordingRepository recordingRepository,
      EgressGateway egressGateway,
      RecordingStorage recordingStorage,
      MeetingLookup meetingLookup,
      ParticipantDirectory participantDirectory,
      Clock clock) {
    this.recordingRepository = recordingRepository;
    this.egressGateway = egressGateway;
    this.recordingStorage = recordingStorage;
    this.meetingLookup = meetingLookup;
    this.participantDirectory = participantDirectory;
    this.clock = clock;
  }

  public RecordingView start(String code, UUID hostParticipantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHost(meeting.id(), hostParticipantId);
    UUID sessionId =
        meetingLookup
            .findActiveSessionId(meeting.id())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.CONFLICT, "The meeting is not live"));
    if (!recordingRepository.findActive(meeting.id()).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "The meeting is already recording");
    }
    UUID recordingId = UUID.randomUUID();
    String location = meeting.publicCode() + "/" + recordingId + ".mp4";
    String egressId =
        egressGateway.startRoomComposite(
            meeting.mediaRoomId(), recordingStorage.containerPath(location));
    return toView(
        recordingRepository.save(
            Recording.start(
                recordingId,
                meeting.id(),
                sessionId,
                hostParticipantId,
                egressId,
                location,
                clock.instant())));
  }

  @Transactional
  public RecordingView stop(String code, UUID hostParticipantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHost(meeting.id(), hostParticipantId);
    Recording active =
        recordingRepository.findActive(meeting.id()).stream()
            .findFirst()
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.CONFLICT, "The meeting is not recording"));
    egressGateway.stop(active.egressId());
    return toView(
        recordingRepository.save(active.end(RecordingStatus.COMPLETED, clock.instant())));
  }

  @Transactional(readOnly = true)
  public List<RecordingView> list(String code, UUID participantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireMember(meeting.id(), participantId);
    return recordingRepository.findByMeeting(meeting.id()).stream().map(this::toView).toList();
  }

  @EventListener
  @Transactional
  public void onSessionEnded(MeetingSessionEndedEvent event) {
    for (Recording recording : recordingRepository.findActive(event.meetingId())) {
      recordingRepository.save(recording.end(RecordingStatus.COMPLETED, clock.instant()));
    }
  }

  @Transactional
  public void onEgressEnded(String egressId, boolean completed) {
    recordingRepository
        .findByEgressId(egressId)
        .ifPresent(
            recording ->
                recordingRepository.save(
                    recording.end(
                        completed ? RecordingStatus.COMPLETED : RecordingStatus.FAILED,
                        clock.instant())));
  }

  private MeetingInfo findMeeting(String code) {
    return meetingLookup
        .findByPublicCode(code)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
  }

  private RecordingView toView(Recording recording) {
    return new RecordingView(
        recording.id(),
        recording.startedByParticipantId(),
        recording.status(),
        recording.fileLocation(),
        recordingStorage.hostPath(recording.fileLocation()),
        recording.startedAt(),
        recording.endedAt());
  }
}
