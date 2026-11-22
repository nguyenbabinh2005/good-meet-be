package com.practice.goodmeet.modules.summary.application;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.summary.domain.ActionItem;
import com.practice.goodmeet.modules.summary.domain.MeetingMinutes;
import com.practice.goodmeet.modules.summary.domain.MeetingMinutesRepository;
import com.practice.goodmeet.modules.summary.domain.MinutesContent;
import com.practice.goodmeet.modules.summary.domain.MinutesStatus;
import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import com.practice.goodmeet.modules.transcript.contract.TranscriptReader;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MinutesService {

  public record ActionItemView(String assignee, String task, String deadline) {}

  public record MinutesView(
      UUID id,
      UUID meetingId,
      UUID sessionId,
      MinutesStatus status,
      String summaryText,
      List<String> discussionPoints,
      List<String> decisions,
      List<ActionItemView> actionItems,
      String errorMessage,
      Instant createdAt) {}

  private final MeetingMinutesRepository minutesRepository;
  private final MinutesGenerator minutesGenerator;
  private final TranscriptReader transcriptReader;
  private final MeetingLookup meetingLookup;
  private final ParticipantDirectory participantDirectory;
  private final Clock clock;

  MinutesService(
      MeetingMinutesRepository minutesRepository,
      MinutesGenerator minutesGenerator,
      TranscriptReader transcriptReader,
      MeetingLookup meetingLookup,
      ParticipantDirectory participantDirectory,
      Clock clock) {
    this.minutesRepository = minutesRepository;
    this.minutesGenerator = minutesGenerator;
    this.transcriptReader = transcriptReader;
    this.meetingLookup = meetingLookup;
    this.participantDirectory = participantDirectory;
    this.clock = clock;
  }

  public MinutesView generate(String code, UUID userId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHostByUser(meeting.id(), userId);
    UUID sessionId =
        transcriptReader
            .findLatestSessionId(meeting.id())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.CONFLICT, "The meeting has no transcript to summarize"));
    if (minutesRepository.existsBySession(sessionId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "The session already has minutes");
    }
    return toView(produce(meeting, sessionId, transcriptReader.findBySession(sessionId)));
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onSessionEnded(MeetingSessionEndedEvent event) {
    if (minutesRepository.existsBySession(event.sessionId())) {
      return;
    }
    List<TranscriptLine> lines = transcriptReader.findBySession(event.sessionId());
    if (lines.isEmpty()) {
      return;
    }
    meetingLookup
        .findById(event.meetingId())
        .ifPresent(meeting -> produceQuietly(meeting, event.sessionId(), lines));
  }

  public MinutesView latest(String code, UUID userId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHostByUser(meeting.id(), userId);
    return minutesRepository
        .findLatestCompleted(meeting.id())
        .map(MinutesService::toView)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No minutes yet"));
  }

  public List<MinutesView> history(String code, UUID userId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHostByUser(meeting.id(), userId);
    return minutesRepository.findByMeeting(meeting.id()).stream()
        .map(MinutesService::toView)
        .toList();
  }

  private MeetingMinutes produce(MeetingInfo meeting, UUID sessionId, List<TranscriptLine> lines) {
    if (lines.isEmpty()) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "The meeting has no transcript to summarize");
    }
    MeetingMinutes started = start(meeting.id(), sessionId);
    try {
      MinutesGenerator.GeneratedMinutes generated =
          minutesGenerator.generate(meeting.title(), lines);
      return minutesRepository.save(started.complete(generated.summaryText(), generated.content()));
    } catch (RuntimeException exception) {
      return minutesRepository.save(started.fail(exception.getMessage()));
    }
  }

  private void produceQuietly(MeetingInfo meeting, UUID sessionId, List<TranscriptLine> lines) {
    try {
      produce(meeting, sessionId, lines);
    } catch (ResponseStatusException exception) {
      return;
    }
  }

  private MeetingMinutes start(UUID meetingId, UUID sessionId) {
    try {
      return minutesRepository.save(MeetingMinutes.start(meetingId, sessionId, clock.instant()));
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "The session already has minutes");
    }
  }

  private MeetingInfo findMeeting(String code) {
    return meetingLookup
        .findByPublicCode(code)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
  }

  private static MinutesView toView(MeetingMinutes minutes) {
    MinutesContent content = minutes.content();
    return new MinutesView(
        minutes.id(),
        minutes.meetingId(),
        minutes.sessionId(),
        minutes.status(),
        minutes.summaryText(),
        content == null ? List.of() : content.discussionPoints(),
        content == null ? List.of() : content.decisions(),
        content == null
            ? List.of()
            : content.actionItems().stream().map(MinutesService::toView).toList(),
        minutes.errorMessage(),
        minutes.createdAt());
  }

  private static ActionItemView toView(ActionItem item) {
    return new ActionItemView(item.assignee(), item.task(), item.deadline());
  }
}
