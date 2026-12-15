package com.practice.goodmeet.modules.summary.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MinutesServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final MeetingMinutesRepository repository = mock(MeetingMinutesRepository.class);
  private final MinutesGenerator generator = mock(MinutesGenerator.class);
  private final TranscriptReader transcriptReader = mock(TranscriptReader.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);

  private final MinutesService service =
      new MinutesService(
          repository,
          generator,
          transcriptReader,
          meetingLookup,
          participantDirectory,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID userId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final MeetingInfo meeting =
      new MeetingInfo(
          UUID.randomUUID(),
          CODE,
          "Họp tuần",
          MeetingStatus.ACTIVE,
          null,
          null,
          "meeting-x",
          false,
          true,
          false);
  private final List<TranscriptLine> lines =
      List.of(new TranscriptLine(UUID.randomUUID(), "An", "Xin chào", "vi", NOW));
  private final MinutesContent content =
      new MinutesContent(
          List.of("Ý 1", "Ý 2"),
          List.of("Quyết định 1"),
          List.of(new ActionItem("An", "Viết báo cáo", null)));

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.of(meeting));
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  private void givenTranscript() {
    when(transcriptReader.findLatestSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(lines);
  }

  private List<MeetingMinutes> savedMinutes(int times) {
    ArgumentCaptor<MeetingMinutes> captor = ArgumentCaptor.forClass(MeetingMinutes.class);
    verify(repository, times(times)).save(captor.capture());
    return captor.getAllValues();
  }

  @Test
  void generateFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.generate("gm-none", userId), HttpStatus.NOT_FOUND);

    verifyNoInteractions(participantDirectory);
  }

  @Test
  void generateRequiresHostByUser() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHostByUser(meeting.id(), userId);

    assertStatus(() -> service.generate(CODE, userId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(transcriptReader, generator);
  }

  @Test
  void generateFailsWith409WhenThereIsNoTranscript() {
    when(transcriptReader.findLatestSessionId(meeting.id())).thenReturn(Optional.empty());

    assertStatus(() -> service.generate(CODE, userId), HttpStatus.CONFLICT);

    verify(repository, never()).save(any());
  }

  @Test
  void generateDoesNotRetryWhenSessionAlreadyHasMinutes() {
    when(transcriptReader.findLatestSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(repository.existsBySession(sessionId)).thenReturn(true);

    assertStatus(() -> service.generate(CODE, userId), HttpStatus.CONFLICT);

    verify(generator, never()).generate(any(), any());
    verify(repository, never()).save(any());
  }

  @Test
  void generateFailsWith409WhenTranscriptLinesAreEmpty() {
    when(transcriptReader.findLatestSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(List.of());

    assertStatus(() -> service.generate(CODE, userId), HttpStatus.CONFLICT);

    verify(generator, never()).generate(any(), any());
    verify(repository, never()).save(any());
  }

  @Test
  void generateFailsWith409WhenStartingHitsUniqueConstraint() {
    givenTranscript();
    when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

    assertStatus(() -> service.generate(CODE, userId), HttpStatus.CONFLICT);

    verify(generator, never()).generate(any(), any());
  }

  @Test
  void generatePassesTitleAndLinesToGenerator() {
    givenTranscript();
    when(generator.generate("Họp tuần", lines))
        .thenReturn(new MinutesGenerator.GeneratedMinutes("Tóm tắt", content));

    service.generate(CODE, userId);

    verify(generator).generate("Họp tuần", lines);
  }

  @Test
  void generateSavesGeneratingThenCompleted() {
    givenTranscript();
    when(generator.generate(any(), any()))
        .thenReturn(new MinutesGenerator.GeneratedMinutes("Tóm tắt", content));

    service.generate(CODE, userId);

    List<MeetingMinutes> saved = savedMinutes(2);
    assertThat(saved.get(0).status()).isEqualTo(MinutesStatus.GENERATING);
    assertThat(saved.get(1).status()).isEqualTo(MinutesStatus.COMPLETED);
    assertThat(saved.get(1).id()).isEqualTo(saved.get(0).id());
  }

  @Test
  void generateReturnsCompletedView() {
    givenTranscript();
    when(generator.generate(any(), any()))
        .thenReturn(new MinutesGenerator.GeneratedMinutes("Tóm tắt", content));

    MinutesService.MinutesView view = service.generate(CODE, userId);

    assertThat(view.status()).isEqualTo(MinutesStatus.COMPLETED);
    assertThat(view.meetingId()).isEqualTo(meeting.id());
    assertThat(view.sessionId()).isEqualTo(sessionId);
    assertThat(view.summaryText()).isEqualTo("Tóm tắt");
    assertThat(view.discussionPoints()).containsExactly("Ý 1", "Ý 2");
    assertThat(view.decisions()).containsExactly("Quyết định 1");
    assertThat(view.actionItems())
        .extracting(
            MinutesService.ActionItemView::assignee,
            MinutesService.ActionItemView::task,
            MinutesService.ActionItemView::deadline)
        .containsExactly(tuple("An", "Viết báo cáo", null));
    assertThat(view.errorMessage()).isNull();
    assertThat(view.createdAt()).isEqualTo(NOW);
  }

  @Test
  void generateStoresFailedMinutesWhenGeneratorThrows() {
    givenTranscript();
    when(generator.generate(any(), any())).thenThrow(new MinutesGenerationException("boom"));

    MinutesService.MinutesView view = service.generate(CODE, userId);

    assertThat(view.status()).isEqualTo(MinutesStatus.FAILED);
    assertThat(view.errorMessage()).isEqualTo("boom");
    assertThat(view.summaryText()).isNull();
    assertThat(view.discussionPoints()).isEmpty();
    assertThat(view.decisions()).isEmpty();
    assertThat(view.actionItems()).isEmpty();
    List<MeetingMinutes> saved = savedMinutes(2);
    assertThat(saved.get(1).status()).isEqualTo(MinutesStatus.FAILED);
  }

  @Test
  void generateUsesDefaultErrorMessageWhenExceptionHasNone() {
    givenTranscript();
    when(generator.generate(any(), any())).thenThrow(new IllegalStateException());

    MinutesService.MinutesView view = service.generate(CODE, userId);

    assertThat(view.status()).isEqualTo(MinutesStatus.FAILED);
    assertThat(view.errorMessage()).isEqualTo("Unknown error");
  }

  @Test
  void onSessionEndedSkipsWhenMinutesAlreadyExist() {
    when(repository.existsBySession(sessionId)).thenReturn(true);

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verify(generator, never()).generate(any(), any());
    verify(repository, never()).save(any());
  }

  @Test
  void onSessionEndedSkipsWhenTranscriptIsEmpty() {
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(List.of());

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verify(generator, never()).generate(any(), any());
    verify(repository, never()).save(any());
  }

  @Test
  void onSessionEndedSkipsWhenMeetingIsMissing() {
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(lines);
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.empty());

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verify(generator, never()).generate(any(), any());
    verify(repository, never()).save(any());
  }

  @Test
  void onSessionEndedGeneratesAndStoresCompletedMinutes() {
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(lines);
    when(generator.generate("Họp tuần", lines))
        .thenReturn(new MinutesGenerator.GeneratedMinutes("Tóm tắt", content));

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    List<MeetingMinutes> saved = savedMinutes(2);
    assertThat(saved.get(1).status()).isEqualTo(MinutesStatus.COMPLETED);
    assertThat(saved.get(1).sessionId()).isEqualTo(sessionId);
    assertThat(saved.get(1).meetingId()).isEqualTo(meeting.id());
  }

  @Test
  void onSessionEndedStoresFailedMinutesWhenGeneratorThrows() {
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(lines);
    when(generator.generate(any(), any())).thenThrow(new MinutesGenerationException("boom"));

    assertThatCode(
            () -> service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId)))
        .doesNotThrowAnyException();

    List<MeetingMinutes> saved = savedMinutes(2);
    assertThat(saved.get(1).status()).isEqualTo(MinutesStatus.FAILED);
    assertThat(saved.get(1).errorMessage()).isEqualTo("boom");
  }

  @Test
  void onSessionEndedSwallowsConflictFromUniqueConstraint() {
    when(repository.existsBySession(sessionId)).thenReturn(false);
    when(transcriptReader.findBySession(sessionId)).thenReturn(lines);
    when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

    assertThatCode(
            () -> service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId)))
        .doesNotThrowAnyException();

    verify(generator, never()).generate(any(), any());
  }

  @Test
  void latestReturnsLatestCompletedMinutes() {
    MeetingMinutes completed =
        MeetingMinutes.start(meeting.id(), sessionId, NOW).complete("Tóm tắt", content);
    when(repository.findLatestCompleted(meeting.id())).thenReturn(Optional.of(completed));

    MinutesService.MinutesView view = service.latest(CODE, userId);

    assertThat(view.id()).isEqualTo(completed.id());
    assertThat(view.status()).isEqualTo(MinutesStatus.COMPLETED);
    assertThat(view.summaryText()).isEqualTo("Tóm tắt");
  }

  @Test
  void latestFailsWith404WhenNothingIsCompleted() {
    when(repository.findLatestCompleted(meeting.id())).thenReturn(Optional.empty());

    assertStatus(() -> service.latest(CODE, userId), HttpStatus.NOT_FOUND);
  }

  @Test
  void latestRequiresHostByUser() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHostByUser(meeting.id(), userId);

    assertStatus(() -> service.latest(CODE, userId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(repository);
  }

  @Test
  void historyReturnsAllVersionsIncludingFailedOnes() {
    MeetingMinutes completed =
        MeetingMinutes.start(meeting.id(), sessionId, NOW).complete("Tóm tắt", content);
    MeetingMinutes failed = MeetingMinutes.start(meeting.id(), UUID.randomUUID(), NOW).fail("boom");
    when(repository.findByMeeting(meeting.id())).thenReturn(List.of(completed, failed));

    List<MinutesService.MinutesView> history = service.history(CODE, userId);

    assertThat(history)
        .extracting(MinutesService.MinutesView::status)
        .containsExactly(MinutesStatus.COMPLETED, MinutesStatus.FAILED);
    assertThat(history.get(1).discussionPoints()).isEmpty();
    assertThat(history.get(1).actionItems()).isEmpty();
    assertThat(history.get(1).errorMessage()).isEqualTo("boom");
  }

  @Test
  void historyRequiresHostByUser() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHostByUser(meeting.id(), userId);

    assertStatus(() -> service.history(CODE, userId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(repository);
  }
}
