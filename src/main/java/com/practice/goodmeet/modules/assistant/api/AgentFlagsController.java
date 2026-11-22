package com.practice.goodmeet.modules.assistant.api;

import com.practice.goodmeet.modules.assistant.application.AssistantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AgentFlagsController {

  private final AssistantService assistantService;

  AgentFlagsController(AssistantService assistantService) {
    this.assistantService = assistantService;
  }

  @GetMapping("/internal/media-rooms/{roomId}/agent-flags")
  AssistantService.AgentFlagsView flags(@PathVariable String roomId) {
    return assistantService.agentFlags(roomId);
  }
}
