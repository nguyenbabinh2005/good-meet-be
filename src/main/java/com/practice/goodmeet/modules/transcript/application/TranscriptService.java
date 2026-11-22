package com.practice.goodmeet.modules.transcript.application;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.contract.MeetingSettings;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.transcript.domain.PendingUtterance;
import com.practice.goodmeet.modules.transcript.domain.PendingUtteranceStore;
import com.practice.goodmeet.modules.transcript.domain.Transcript;
import com.practice.goodmeet.modules.transcript.domain.TranscriptRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TranscriptService {

  private static final Duration DEBOUNCE = Duration.ofSeconds(2);

  public record NotesView(boolean enabled) {}

  public record TranscriptView(
      UUID id,
      UUID sessionId,
      UUID participantId,
      String speakerName,
      String content,
      String language,
      Instant spokenAt) {}

  private final TranscriptRepository transcriptRepository;
  private final PendingUtteranceStore pendingStore;
  private final MeetingLookup meetingLookup;
  private final MeetingSettings meetingSettings;
  private final ParticipantDirectory participantDirectory;
  private final Clock clock;

  TranscriptService(
      TranscriptRepository transcriptRepository,
      PendingUtteranceStore pendingStore,
      MeetingLookup meetingLookup,
      MeetingSettings meetingSettings,
      ParticipantDirectory participantDirectory,
      Clock clock) {
    this.transcriptRepository = transcriptRepository;
    this.pendingStore = pendingStore;
    this.meetingLookup = meetingLookup;
    this.meetingSettings = meetingSettings;
    this.participantDirectory = participantDirectory;
    this.clock = clock;
  }

  public NotesView setNotes(String code, UUID hostParticipantId, boolean enabled) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHost(meeting.id(), hostParticipantId);
    meetingSettings.update(meeting.id(), null, enabled, null);
    return new NotesView(enabled);
  }

  public void receive(String code, String participantIdentity, String content, String language) {
    MeetingInfo meeting = findMeeting(code);
    ParticipantInfo speaker = findSpeaker(meeting, participantIdentity);
    String text = normalize(content);
    if (text.isEmpty() || !meeting.notesEnabled()) {
      return;
    }
    Optional<UUID> sessionId = meetingLookup.findActiveSessionId(meeting.id());
    if (sessionId.isEmpty()) {
      return;
    }
    pendingStore.append(
        PendingUtterance.start(
            meeting.id(),
            sessionId.get(),
            speaker.id(),
            speaker.displayName(),
            blankToNull(language),
            text,
            clock.instant()));
  }

  @Transactional(readOnly = true)
  public List<TranscriptView> history(String code, UUID participantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireMember(meeting.id(), participantId);
    return transcriptRepository.findByMeeting(meeting.id()).stream()
        .map(TranscriptService::toView)
        .toList();
  }

  @Scheduled(fixedDelay = 500)
  public void flushIdle() {
    save(pendingStore.removeIdle(clock.instant().minus(DEBOUNCE)));
  }

  @EventListener
  public void onSessionEnded(MeetingSessionEndedEvent event) {
    save(pendingStore.removeByMeeting(event.meetingId()));
  }

  private void save(List<PendingUtterance> utterances) {
    for (PendingUtterance utterance : utterances) {
      String content = utterance.content();
      if (content.isBlank() || !notesEnabled(utterance.meetingId()) || isDuplicate(utterance)) {
        continue;
      }
      transcriptRepository.save(
          Transcript.create(
              utterance.meetingId(),
              utterance.sessionId(),
              utterance.participantId(),
              utterance.speakerName(),
              content,
              utterance.language(),
              utterance.firstSpokenAt()));
    }
  }

  private boolean notesEnabled(UUID meetingId) {
    return meetingLookup.findById(meetingId).map(MeetingInfo::notesEnabled).orElse(false);
  }

  private boolean isDuplicate(PendingUtterance utterance) {
    return transcriptRepository
        .findLatest(utterance.sessionId(), utterance.participantId())
        .map(last -> last.content().equalsIgnoreCase(utterance.content()))
        .orElse(false);
  }

  private MeetingInfo findMeeting(String code) {
    return meetingLookup
        .findByPublicCode(code)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
  }

  private ParticipantInfo findSpeaker(MeetingInfo meeting, String identity) {
    try {
      UUID participantId = UUID.fromString(identity.substring(identity.indexOf('_') + 1));
      return participantDirectory
          .findById(participantId)
          .filter(participant -> participant.meetingId().equals(meeting.id()))
          .orElseThrow(
              () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Participant not found"));
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Participant identity is invalid");
    }
  }

  private static String normalize(String content) {
    return content == null ? "" : content.strip().replaceAll("\\s+", " ");
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static TranscriptView toView(Transcript transcript) {
    return new TranscriptView(
        transcript.id(),
        transcript.sessionId(),
        transcript.participantId(),
        transcript.speakerName(),
        transcript.content(),
        transcript.language(),
        transcript.spokenAt());
  }
}
