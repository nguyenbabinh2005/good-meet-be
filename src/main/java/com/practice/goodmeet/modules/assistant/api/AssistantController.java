package com.practice.goodmeet.modules.assistant.api;

import com.practice.goodmeet.modules.assistant.application.AssistantService;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AssistantController {

  record AssistantRequest(@NotNull Boolean enabled) {}

  private final AssistantService assistantService;

  AssistantController(AssistantService assistantService) {
    this.assistantService = assistantService;
  }

  @RequirePermission("assistant.manage")
  @PutMapping("/meetings/{code}/assistant")
  AssistantService.AssistantView setAssistant(
      @PathVariable String code,
      @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId,
      @Valid @RequestBody AssistantRequest request) {
    return assistantService.setAssistant(code, participantId, request.enabled());
  }
}
