package com.practice.goodmeet.modules.transcript.application;

import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import com.practice.goodmeet.modules.transcript.contract.TranscriptReader;
import com.practice.goodmeet.modules.transcript.domain.TranscriptRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TranscriptReaderService implements TranscriptReader {

  private final TranscriptRepository transcriptRepository;

  TranscriptReaderService(TranscriptRepository transcriptRepository) {
    this.transcriptRepository = transcriptRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> findLatestSessionId(UUID meetingId) {
    return transcriptRepository.findLatestSessionId(meetingId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<TranscriptLine> findBySession(UUID sessionId) {
    return transcriptRepository.findBySession(sessionId).stream()
        .map(
            transcript ->
                new TranscriptLine(
                    transcript.participantId(),
                    transcript.speakerName(),
                    transcript.content(),
                    transcript.language(),
                    transcript.spokenAt()))
        .toList();
  }
}
