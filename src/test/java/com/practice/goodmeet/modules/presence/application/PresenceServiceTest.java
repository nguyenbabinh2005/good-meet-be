package com.practice.goodmeet.modules.presence.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import com.practice.goodmeet.modules.presence.domain.RaisedHandStore;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PresenceServiceTest {

  private static final String CODE = "gm-abcd-efgh";

  private final RaisedHandStore raisedHandStore = mock(RaisedHandStore.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);

  private final PresenceService service =
      new PresenceService(raisedHandStore, meetingLookup, participantDirectory);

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
  private final ParticipantInfo host =
      new ParticipantInfo(
          UUID.randomUUID(), meeting.id(), UUID.randomUUID(), "Host", ParticipantRole.HOST, "user_host");
  private final ParticipantInfo member =
      new ParticipantInfo(
          UUID.randomUUID(),
          meeting.id(),
          UUID.randomUUID(),
          "Member",
          ParticipantRole.PARTICIPANT,
          "user_member");

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(participantDirectory.requireMember(meeting.id(), member.id())).thenReturn(member);
    when(participantDirectory.findById(member.id())).thenReturn(Optional.of(member));
    when(participantDirectory.findById(host.id())).thenReturn(Optional.of(host));
  }

  @Test
  void handsListsRaisedParticipantsInOrderAndSkipsUnknownOnes() {
    when(raisedHandStore.findByMeeting(meeting.id()))
        .thenReturn(List.of(member.id(), UUID.randomUUID(), host.id()));

    PresenceService.Hands hands = service.hands(CODE, member.id());

    assertThat(hands.meetingId()).isEqualTo(meeting.id());
    assertThat(hands.raisedParticipants())
        .containsExactly(
            new PresenceService.RaisedHand(member.id(), "Member"),
            new PresenceService.RaisedHand(host.id(), "Host"));
    verify(participantDirectory).requireMember(meeting.id(), member.id());
  }

  @Test
  void handsRequiresMember() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), host.id());

    assertStatus(() -> service.hands(CODE, host.id()), HttpStatus.FORBIDDEN);
  }

  @Test
  void handsFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.hands("gm-none", member.id()), HttpStatus.NOT_FOUND);
  }

  @Test
  void setHandRaisesAndReturnsChangeWithAllRaisedHands() {
    when(raisedHandStore.raise(meeting.id(), member.id())).thenReturn(true);
    when(raisedHandStore.findByMeeting(meeting.id())).thenReturn(List.of(member.id()));

    Optional<PresenceService.HandsChanged> changed = service.setHand(CODE, member.id(), true);

    assertThat(changed).isPresent();
    assertThat(changed.get().meetingId()).isEqualTo(meeting.id());
    assertThat(changed.get().participantId()).isEqualTo(member.id());
    assertThat(changed.get().raised()).isTrue();
    assertThat(changed.get().raisedParticipants())
        .containsExactly(new PresenceService.RaisedHand(member.id(), "Member"));
  }

  @Test
  void setHandLowersAndReturnsChange() {
    when(raisedHandStore.lower(meeting.id(), member.id())).thenReturn(true);
    when(raisedHandStore.findByMeeting(meeting.id())).thenReturn(List.of());

    Optional<PresenceService.HandsChanged> changed = service.setHand(CODE, member.id(), false);

    assertThat(changed).isPresent();
    assertThat(changed.get().raised()).isFalse();
    assertThat(changed.get().raisedParticipants()).isEmpty();
    verify(raisedHandStore, never()).raise(meeting.id(), member.id());
  }

  @Test
  void setHandReturnsEmptyWhenHandIsAlreadyRaised() {
    when(raisedHandStore.raise(meeting.id(), member.id())).thenReturn(false);

    assertThat(service.setHand(CODE, member.id(), true)).isEmpty();
  }

  @Test
  void setHandReturnsEmptyWhenHandIsAlreadyLowered() {
    when(raisedHandStore.lower(meeting.id(), member.id())).thenReturn(false);

    assertThat(service.setHand(CODE, member.id(), false)).isEmpty();
  }

  @Test
  void setHandRequiresMember() {
    UUID stranger = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), stranger);

    assertStatus(() -> service.setHand(CODE, stranger, true), HttpStatus.FORBIDDEN);

    verify(raisedHandStore, never()).raise(meeting.id(), stranger);
  }

  @Test
  void lowerHandLetsHostLowerSomeoneElsesHand() {
    when(raisedHandStore.lower(meeting.id(), member.id())).thenReturn(true);
    when(raisedHandStore.findByMeeting(meeting.id())).thenReturn(List.of());

    Optional<PresenceService.HandsChanged> changed =
        service.lowerHand(CODE, host.id(), member.id());

    assertThat(changed).isPresent();
    assertThat(changed.get().participantId()).isEqualTo(member.id());
    assertThat(changed.get().raised()).isFalse();
    verify(participantDirectory).requireHost(meeting.id(), host.id());
  }

  @Test
  void lowerHandReturnsEmptyWhenHandWasNotRaised() {
    when(raisedHandStore.lower(meeting.id(), member.id())).thenReturn(false);

    assertThat(service.lowerHand(CODE, host.id(), member.id())).isEmpty();
  }

  @Test
  void lowerHandFailsWith404WhenTargetIsUnknown() {
    assertStatus(
        () -> service.lowerHand(CODE, host.id(), UUID.randomUUID()), HttpStatus.NOT_FOUND);
  }

  @Test
  void lowerHandFailsWith404WhenTargetBelongsToAnotherMeeting() {
    UUID stranger = UUID.randomUUID();
    when(participantDirectory.findById(stranger))
        .thenReturn(
            Optional.of(
                new ParticipantInfo(
                    stranger, UUID.randomUUID(), null, "Khác", ParticipantRole.GUEST, "guest_x")));

    assertStatus(() -> service.lowerHand(CODE, host.id(), stranger), HttpStatus.NOT_FOUND);

    verify(raisedHandStore, never()).lower(meeting.id(), stranger);
  }

  @Test
  void lowerHandRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), member.id());

    assertStatus(
        () -> service.lowerHand(CODE, member.id(), host.id()), HttpStatus.FORBIDDEN);

    verify(raisedHandStore, never()).lower(meeting.id(), host.id());
  }

  @Test
  void reactReturnsReactionOfMember() {
    PresenceService.Reaction reaction = service.react(CODE, member.id(), "👍");

    assertThat(reaction.meetingId()).isEqualTo(meeting.id());
    assertThat(reaction.participantId()).isEqualTo(member.id());
    assertThat(reaction.displayName()).isEqualTo("Member");
    assertThat(reaction.emoji()).isEqualTo("👍");
  }

  @Test
  void reactStripsEmoji() {
    assertThat(service.react(CODE, member.id(), "  🎉 ").emoji()).isEqualTo("🎉");
  }

  @Test
  void reactAcceptsEmojiOfMaximumLength() {
    String emoji = "a".repeat(20);

    assertThat(service.react(CODE, member.id(), emoji).emoji()).isEqualTo(emoji);
  }

  @Test
  void reactRejectsEmojiLongerThanLimit() {
    assertStatus(() -> service.react(CODE, member.id(), "a".repeat(21)), HttpStatus.BAD_REQUEST);
  }

  @Test
  void reactRejectsBlankEmoji() {
    assertStatus(() -> service.react(CODE, member.id(), "   "), HttpStatus.BAD_REQUEST);
  }

  @Test
  void reactRejectsNullEmoji() {
    assertStatus(() -> service.react(CODE, member.id(), null), HttpStatus.BAD_REQUEST);
  }

  @Test
  void reactRequiresMember() {
    UUID stranger = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), stranger);

    assertStatus(() -> service.react(CODE, stranger, "👍"), HttpStatus.FORBIDDEN);
  }

  @Test
  void onSessionEndedClearsRaisedHandsOfMeeting() {
    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), UUID.randomUUID()));

    verify(raisedHandStore).clear(meeting.id());
  }
}
