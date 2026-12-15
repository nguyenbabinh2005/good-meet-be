package com.practice.goodmeet.modules.transcript.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import com.practice.goodmeet.modules.transcript.domain.Transcript;
import com.practice.goodmeet.modules.transcript.domain.TranscriptRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TranscriptReaderServiceTest {

  private static final Instant SPOKEN = Instant.parse("2026-01-01T00:00:00Z");

  private final TranscriptRepository repository = mock(TranscriptRepository.class);
  private final TranscriptReaderService service = new TranscriptReaderService(repository);

  @Test
  void findLatestSessionIdDelegatesToRepository() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    when(repository.findLatestSessionId(meetingId)).thenReturn(Optional.of(sessionId));

    assertThat(service.findLatestSessionId(meetingId)).contains(sessionId);
  }

  @Test
  void findLatestSessionIdIsEmptyWhenMeetingHasNoTranscript() {
    assertThat(service.findLatestSessionId(UUID.randomUUID())).isEmpty();
  }

  @Test
  void findBySessionMapsTranscriptsToLinesInOrder() {
    UUID sessionId = UUID.randomUUID();
    UUID participantId = UUID.randomUUID();
    Transcript first =
        Transcript.create(UUID.randomUUID(), sessionId, participantId, "An", "Xin chào", "vi", SPOKEN);
    Transcript second =
        Transcript.create(
            UUID.randomUUID(), sessionId, participantId, "An", "Hello", null, SPOKEN.plusSeconds(5));
    when(repository.findBySession(sessionId)).thenReturn(List.of(first, second));

    List<TranscriptLine> lines = service.findBySession(sessionId);

    assertThat(lines)
        .containsExactly(
            new TranscriptLine(participantId, "An", "Xin chào", "vi", SPOKEN),
            new TranscriptLine(participantId, "An", "Hello", null, SPOKEN.plusSeconds(5)));
  }

  @Test
  void findBySessionIsEmptyWhenSessionHasNoTranscript() {
    assertThat(service.findBySession(UUID.randomUUID())).isEmpty();
  }
}
