package com.practice.goodmeet.modules.chat.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.chat.domain.ChatMessage;
import com.practice.goodmeet.modules.chat.domain.ChatMessageRepository;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ChatServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final ChatMessageRepository repository = mock(ChatMessageRepository.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);

  private final ChatService service =
      new ChatService(repository, meetingLookup, participantDirectory, Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID sessionId = UUID.randomUUID();
  private final MeetingInfo meeting =
      new MeetingInfo(
          UUID.randomUUID(),
          CODE,
          "Họp",
          MeetingStatus.ACTIVE,
          null,
          null,
          "meeting-x",
          false,
          false,
          false);
  private final ParticipantInfo sender =
      new ParticipantInfo(
          UUID.randomUUID(),
          meeting.id(),
          UUID.randomUUID(),
          "An",
          ParticipantRole.PARTICIPANT,
          "user_an");

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(participantDirectory.requireMember(meeting.id(), sender.id())).thenReturn(sender);
    when(participantDirectory.findById(sender.id())).thenReturn(Optional.of(sender));
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  @Test
  void sendStoresStrippedMessageInActiveSession() {
    ChatService.MessageView view = service.send(CODE, sender.id(), "  xin chào \n");

    assertThat(view.content()).isEqualTo("xin chào");
    assertThat(view.senderName()).isEqualTo("An");
    assertThat(view.senderParticipantId()).isEqualTo(sender.id());
    assertThat(view.meetingId()).isEqualTo(meeting.id());
    assertThat(view.sentAt()).isEqualTo(NOW);
    ArgumentCaptor<ChatMessage> saved = ArgumentCaptor.forClass(ChatMessage.class);
    verify(repository).save(saved.capture());
    assertThat(saved.getValue().sessionId()).isEqualTo(sessionId);
  }

  @Test
  void sendAcceptsMessageOfMaximumLength() {
    String content = "a".repeat(2000);

    assertThat(service.send(CODE, sender.id(), content).content()).isEqualTo(content);
  }

  @Test
  void sendRejectsMessageLongerThanLimit() {
    assertStatus(() -> service.send(CODE, sender.id(), "a".repeat(2001)), HttpStatus.BAD_REQUEST);

    verify(repository, never()).save(any());
  }

  @Test
  void sendRejectsBlankMessage() {
    assertStatus(() -> service.send(CODE, sender.id(), "   "), HttpStatus.BAD_REQUEST);

    verify(repository, never()).save(any());
  }

  @Test
  void sendRejectsNullMessage() {
    assertStatus(() -> service.send(CODE, sender.id(), null), HttpStatus.BAD_REQUEST);
  }

  @Test
  void sendFailsWith409WhenMeetingHasNoActiveSession() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.empty());

    assertStatus(() -> service.send(CODE, sender.id(), "hi"), HttpStatus.CONFLICT);

    verify(repository, never()).save(any());
  }

  @Test
  void sendRequiresMember() {
    UUID stranger = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), stranger);

    assertStatus(() -> service.send(CODE, stranger, "hi"), HttpStatus.FORBIDDEN);

    verify(repository, never()).save(any());
  }

  @Test
  void sendFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.send("gm-none", sender.id(), "hi"), HttpStatus.NOT_FOUND);
  }

  @Test
  void historyReturnsMessagesWithSenderNames() {
    ChatMessage first = ChatMessage.create(meeting.id(), sessionId, sender.id(), "một", NOW);
    ChatMessage second = ChatMessage.create(meeting.id(), sessionId, sender.id(), "hai", NOW.plusSeconds(1));
    when(repository.findByMeeting(meeting.id())).thenReturn(List.of(first, second));

    List<ChatService.MessageView> history = service.history(CODE, sender.id());

    assertThat(history)
        .extracting(ChatService.MessageView::content, ChatService.MessageView::senderName)
        .containsExactly(
            org.assertj.core.api.Assertions.tuple("một", "An"),
            org.assertj.core.api.Assertions.tuple("hai", "An"));
    verify(participantDirectory).requireMember(meeting.id(), sender.id());
  }

  @Test
  void historyLooksUpEachSenderOnlyOnce() {
    ChatMessage first = ChatMessage.create(meeting.id(), sessionId, sender.id(), "một", NOW);
    ChatMessage second = ChatMessage.create(meeting.id(), sessionId, sender.id(), "hai", NOW);
    when(repository.findByMeeting(meeting.id())).thenReturn(List.of(first, second));

    service.history(CODE, sender.id());

    verify(participantDirectory, times(1)).findById(sender.id());
  }

  @Test
  void historyUsesUnknownForMissingSender() {
    UUID gone = UUID.randomUUID();
    when(repository.findByMeeting(meeting.id()))
        .thenReturn(List.of(ChatMessage.create(meeting.id(), sessionId, gone, "hi", NOW)));

    assertThat(service.history(CODE, sender.id()).get(0).senderName()).isEqualTo("Unknown");
  }

  @Test
  void historyIsEmptyWhenNobodyChatted() {
    when(repository.findByMeeting(meeting.id())).thenReturn(List.of());

    assertThat(service.history(CODE, sender.id())).isEmpty();
  }

  @Test
  void historyRequiresMember() {
    UUID stranger = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), stranger);

    assertStatus(() -> service.history(CODE, stranger), HttpStatus.FORBIDDEN);

    verify(repository, never()).findByMeeting(any());
  }
}
