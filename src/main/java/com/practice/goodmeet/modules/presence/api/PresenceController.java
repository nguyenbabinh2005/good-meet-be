package com.practice.goodmeet.modules.presence.api;

import com.practice.goodmeet.modules.presence.application.PresenceService;
import com.practice.goodmeet.shared.ApiHeaders;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/meetings/{code}")
class PresenceController {

  record HandRequest(@NotNull Boolean raised) {}

  record ReactionRequest(@NotBlank @Size(max = 20) String emoji) {}

  private final PresenceService presenceService;
  private final SimpMessagingTemplate messagingTemplate;

  PresenceController(PresenceService presenceService, SimpMessagingTemplate messagingTemplate) {
    this.presenceService = presenceService;
    this.messagingTemplate = messagingTemplate;
  }

  @GetMapping("/hands")
  PresenceService.Hands hands(
      @PathVariable String code, @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    return presenceService.hands(code, participantId);
  }

  @PutMapping("/hand")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void setHand(
      @PathVariable String code,
      @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId,
      @Valid @RequestBody HandRequest request) {
    presenceService
        .setHand(code, participantId, request.raised())
        .ifPresent(this::broadcastHands);
  }

  @PostMapping("/hands/{targetParticipantId}/lower")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void lowerHand(
      @PathVariable String code,
      @PathVariable UUID targetParticipantId,
      @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId) {
    presenceService
        .lowerHand(code, participantId, targetParticipantId)
        .ifPresent(this::broadcastHands);
  }

  @PostMapping("/reactions")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void react(
      @PathVariable String code,
      @RequestHeader(ApiHeaders.PARTICIPANT_ID) UUID participantId,
      @Valid @RequestBody ReactionRequest request) {
    PresenceService.Reaction reaction = presenceService.react(code, participantId, request.emoji());
    messagingTemplate.convertAndSend(
        "/topic/meetings/" + reaction.meetingId() + "/reactions", reaction);
  }

  private void broadcastHands(PresenceService.HandsChanged event) {
    messagingTemplate.convertAndSend("/topic/meetings/" + event.meetingId() + "/hands", event);
  }
}
