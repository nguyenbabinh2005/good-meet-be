package com.practice.goodmeet.modules.participant.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import com.practice.goodmeet.modules.participant.domain.Participant;
import com.practice.goodmeet.modules.participant.domain.ParticipantRepository;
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

class ParticipantServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final ParticipantRepository repository = mock(ParticipantRepository.class);
  private final ParticipantService service =
      new ParticipantService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID meetingId = UUID.randomUUID();
  private final UUID userId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  private Participant stored(ParticipantRole role) {
    UUID owner = role == ParticipantRole.GUEST ? null : userId;
    return Participant.create(meetingId, owner, "An", role, NOW);
  }

  @Test
  void joinCreatesRegisteredParticipant() {
    ParticipantInfo info = service.join(meetingId, userId, "  An ", ParticipantRole.PARTICIPANT);

    assertThat(info.meetingId()).isEqualTo(meetingId);
    assertThat(info.userId()).isEqualTo(userId);
    assertThat(info.displayName()).isEqualTo("An");
    assertThat(info.role()).isEqualTo(ParticipantRole.PARTICIPANT);
    assertThat(info.mediaIdentity()).isEqualTo("user_" + info.id());
    ArgumentCaptor<Participant> saved = ArgumentCaptor.forClass(Participant.class);
    verify(repository).save(saved.capture());
    assertThat(saved.getValue().createdAt()).isEqualTo(NOW);
  }

  @Test
  void joinCreatesHost() {
    ParticipantInfo info = service.join(meetingId, userId, "An", ParticipantRole.HOST);

    assertThat(info.role()).isEqualTo(ParticipantRole.HOST);
  }

  @Test
  void joinCreatesAnonymousGuest() {
    ParticipantInfo info = service.join(meetingId, null, "Khách", ParticipantRole.GUEST);

    assertThat(info.userId()).isNull();
    assertThat(info.role()).isEqualTo(ParticipantRole.GUEST);
    assertThat(info.mediaIdentity()).isEqualTo("guest_" + info.id());
  }

  @Test
  void joinReturnsExistingParticipantOfSameUserWithoutSaving() {
    Participant existing = stored(ParticipantRole.PARTICIPANT);
    when(repository.findByMeetingAndUser(meetingId, userId)).thenReturn(Optional.of(existing));

    ParticipantInfo info = service.join(meetingId, userId, "Tên khác", ParticipantRole.PARTICIPANT);

    assertThat(info.id()).isEqualTo(existing.id());
    assertThat(info.displayName()).isEqualTo("An");
    verify(repository, never()).save(any());
  }

  @Test
  void joinRejectsBlankDisplayName() {
    assertStatus(
        () -> service.join(meetingId, userId, "  ", ParticipantRole.PARTICIPANT),
        HttpStatus.BAD_REQUEST);

    verify(repository, never()).save(any());
  }

  @Test
  void joinRejectsNullDisplayName() {
    assertStatus(
        () -> service.join(meetingId, userId, null, ParticipantRole.PARTICIPANT),
        HttpStatus.BAD_REQUEST);
  }

  @Test
  void joinRejectsNullRole() {
    assertStatus(() -> service.join(meetingId, userId, "An", null), HttpStatus.BAD_REQUEST);
  }

  @Test
  void joinRejectsAnonymousUserWithNonGuestRole() {
    assertStatus(
        () -> service.join(meetingId, null, "An", ParticipantRole.PARTICIPANT),
        HttpStatus.BAD_REQUEST);
    assertStatus(
        () -> service.join(meetingId, null, "An", ParticipantRole.HOST), HttpStatus.BAD_REQUEST);

    verify(repository, never()).save(any());
  }

  @Test
  void joinRejectsRegisteredUserWithGuestRole() {
    assertStatus(
        () -> service.join(meetingId, userId, "An", ParticipantRole.GUEST), HttpStatus.BAD_REQUEST);

    verify(repository, never()).save(any());
  }

  @Test
  void findByIdMapsParticipant() {
    Participant participant = stored(ParticipantRole.PARTICIPANT);
    when(repository.findById(participant.id())).thenReturn(Optional.of(participant));

    Optional<ParticipantInfo> info = service.findById(participant.id());

    assertThat(info).isPresent();
    assertThat(info.get().id()).isEqualTo(participant.id());
    assertThat(info.get().mediaIdentity()).isEqualTo(participant.mediaIdentity());
  }

  @Test
  void findByIdIsEmptyForUnknownParticipant() {
    assertThat(service.findById(UUID.randomUUID())).isEmpty();
  }

  @Test
  void findByUserMapsParticipant() {
    Participant participant = stored(ParticipantRole.HOST);
    when(repository.findByMeetingAndUser(meetingId, userId)).thenReturn(Optional.of(participant));

    assertThat(service.findByUser(meetingId, userId))
        .get()
        .extracting(ParticipantInfo::role)
        .isEqualTo(ParticipantRole.HOST);
  }

  @Test
  void findByUserIsEmptyWhenUserNeverJoined() {
    assertThat(service.findByUser(meetingId, userId)).isEmpty();
  }

  @Test
  void requireMemberReturnsParticipantOfMeeting() {
    Participant participant = stored(ParticipantRole.PARTICIPANT);
    when(repository.findById(participant.id())).thenReturn(Optional.of(participant));

    assertThat(service.requireMember(meetingId, participant.id()).id()).isEqualTo(participant.id());
  }

  @Test
  void requireMemberRejectsUnknownParticipant() {
    assertStatus(
        () -> service.requireMember(meetingId, UUID.randomUUID()), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireMemberRejectsParticipantOfAnotherMeeting() {
    Participant participant = stored(ParticipantRole.PARTICIPANT);
    when(repository.findById(participant.id())).thenReturn(Optional.of(participant));

    assertStatus(
        () -> service.requireMember(UUID.randomUUID(), participant.id()), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireHostReturnsHost() {
    Participant host = stored(ParticipantRole.HOST);
    when(repository.findById(host.id())).thenReturn(Optional.of(host));

    assertThat(service.requireHost(meetingId, host.id()).role()).isEqualTo(ParticipantRole.HOST);
  }

  @Test
  void requireHostRejectsNonHostMember() {
    Participant member = stored(ParticipantRole.PARTICIPANT);
    when(repository.findById(member.id())).thenReturn(Optional.of(member));

    assertStatus(() -> service.requireHost(meetingId, member.id()), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireHostRejectsGuest() {
    Participant guest = stored(ParticipantRole.GUEST);
    when(repository.findById(guest.id())).thenReturn(Optional.of(guest));

    assertStatus(() -> service.requireHost(meetingId, guest.id()), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireHostRejectsOutsider() {
    assertStatus(() -> service.requireHost(meetingId, UUID.randomUUID()), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireHostByUserReturnsHost() {
    Participant host = stored(ParticipantRole.HOST);
    when(repository.findByMeetingAndUser(meetingId, userId)).thenReturn(Optional.of(host));

    assertThat(service.requireHostByUser(meetingId, userId).id()).isEqualTo(host.id());
  }

  @Test
  void requireHostByUserRejectsNonHost() {
    Participant member = stored(ParticipantRole.PARTICIPANT);
    when(repository.findByMeetingAndUser(meetingId, userId)).thenReturn(Optional.of(member));

    assertStatus(() -> service.requireHostByUser(meetingId, userId), HttpStatus.FORBIDDEN);
  }

  @Test
  void requireHostByUserRejectsUserWhoNeverJoined() {
    assertStatus(() -> service.requireHostByUser(meetingId, userId), HttpStatus.FORBIDDEN);
  }

  @Test
  void findHostedMeetingIdsQueriesHostRole() {
    UUID hosted = UUID.randomUUID();
    when(repository.findMeetingIdsByUserAndRole(userId, ParticipantRole.HOST))
        .thenReturn(List.of(hosted));

    assertThat(service.findHostedMeetingIds(userId)).containsExactly(hosted);
  }
}
