package com.practice.goodmeet.modules.transcript.api;

import com.practice.goodmeet.modules.transcript.application.TranscriptService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AgentTranscriptController {

  record SegmentRequest(
      @NotBlank String participantIdentity, String content, @Size(max = 20) String language) {}

  private final TranscriptService transcriptService;

  AgentTranscriptController(TranscriptService transcriptService) {
    this.transcriptService = transcriptService;
  }

  @PostMapping("/internal/meetings/{code}/transcript-segments")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void receive(@PathVariable String code, @Valid @RequestBody SegmentRequest request) {
    transcriptService.receive(
        code, request.participantIdentity(), request.content(), request.language());
  }
}
