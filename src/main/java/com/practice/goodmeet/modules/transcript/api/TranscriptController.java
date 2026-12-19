package com.practice.goodmeet.modules.transcript.api;

import com.practice.goodmeet.modules.transcript.application.TranscriptService;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/meetings/{code}")
class TranscriptController {

  record NotesRequest(@NotNull Boolean enabled) {}

  private final TranscriptService transcriptService;

  TranscriptController(TranscriptService transcriptService) {
    this.transcriptService = transcriptService;
  }

  @RequirePermission("transcripts.manage")
  @PutMapping("/notes")
  TranscriptService.NotesView setNotes(
      @PathVariable String code,
      @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId,
      @Valid @RequestBody NotesRequest request) {
    return transcriptService.setNotes(code, participantId, request.enabled());
  }

  @RequirePermission("transcripts.view")
  @GetMapping("/transcripts")
  List<TranscriptService.TranscriptView> history(
      @PathVariable String code, @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    return transcriptService.history(code, participantId);
  }
}
