package com.practice.goodmeet.modules.recording.api;

import com.practice.goodmeet.modules.recording.application.RecordingService;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/meetings/{code}/recordings")
class RecordingController {

  private final RecordingService recordingService;

  RecordingController(RecordingService recordingService) {
    this.recordingService = recordingService;
  }

  @RequirePermission("recordings.manage")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  RecordingService.RecordingView start(
      @PathVariable String code, @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    return recordingService.start(code, participantId);
  }

  @RequirePermission("recordings.manage")
  @PostMapping("/stop")
  RecordingService.RecordingView stop(
      @PathVariable String code, @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    return recordingService.stop(code, participantId);
  }

  @RequirePermission("recordings.view")
  @GetMapping
  List<RecordingService.RecordingView> list(
      @PathVariable String code, @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    return recordingService.list(code, participantId);
  }
}
