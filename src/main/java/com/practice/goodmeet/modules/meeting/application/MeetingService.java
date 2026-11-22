package com.practice.goodmeet.modules.meeting.application;

import com.practice.goodmeet.modules.identity.contract.UserDirectory;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSettings;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.meeting.domain.Invitation;
import com.practice.goodmeet.modules.meeting.domain.Meeting;
import com.practice.goodmeet.modules.meeting.domain.MeetingRepository;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MeetingService implements MeetingLookup, MeetingSettings {

  private static final String CODE_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

  public record InvitationView(UUID id, String email, Instant createdAt) {}

  public enum Relation {
    HOST,
    INVITED
  }

  public record MeetingView(
      String publicCode,
      String title,
      MeetingStatus status,
      Instant scheduledStartAt,
      Instant scheduledEndAt,
      boolean notesEnabled,
      boolean assistantEnabled,
      Instant createdAt) {}

  public record MyMeetingView(
      String publicCode,
      String title,
      MeetingStatus status,
      Instant scheduledStartAt,
      Instant scheduledEndAt,
      Instant createdAt,
      Relation relation) {}

  private final MeetingRepository meetingRepository;
  private final ParticipantDirectory participantDirectory;
  private final UserDirectory userDirectory;
  private final SessionService sessionService;
  private final InvitationMailer invitationMailer;
  private final Clock clock;

  MeetingService(
      MeetingRepository meetingRepository,
      ParticipantDirectory participantDirectory,
      UserDirectory userDirectory,
      SessionService sessionService,
      InvitationMailer invitationMailer,
      Clock clock) {
    this.meetingRepository = meetingRepository;
    this.participantDirectory = participantDirectory;
    this.userDirectory = userDirectory;
    this.sessionService = sessionService;
    this.invitationMailer = invitationMailer;
    this.clock = clock;
  }

  @Transactional
  public MeetingInfo create(UUID userId, String displayName, String title) {
    Meeting meeting =
        meetingRepository.save(Meeting.instant(newPublicCode(), requireTitle(title), clock.instant()));
    participantDirectory.join(meeting.id(), userId, displayName, ParticipantRole.HOST);
    return toInfo(meeting);
  }

  @Transactional
  public MeetingInfo schedule(
      UUID userId, String displayName, String title, Instant start, Instant end) {
    validateSchedule(start, end);
    Meeting meeting =
        meetingRepository.save(
            Meeting.scheduled(newPublicCode(), requireTitle(title), start, end, clock.instant()));
    participantDirectory.join(meeting.id(), userId, displayName, ParticipantRole.HOST);
    return toInfo(meeting);
  }

  @Transactional
  public MeetingInfo reschedule(String code, UUID userId, Instant start, Instant end) {
    Meeting meeting = requireHostMeetingByUser(code, userId);
    requireStatus(meeting, MeetingStatus.SCHEDULED, "Only a scheduled meeting can be rescheduled");
    validateSchedule(start, end);
    return toInfo(meetingRepository.save(meeting.rescheduled(start, end)));
  }

  @Transactional
  public MeetingInfo cancel(String code, UUID userId) {
    Meeting meeting = requireHostMeetingByUser(code, userId);
    requireStatus(meeting, MeetingStatus.SCHEDULED, "Only a scheduled meeting can be cancelled");
    return toInfo(meetingRepository.save(meeting.cancelled()));
  }

  @Transactional
  public InvitationView invite(String code, UUID userId, String email) {
    Meeting meeting = requireHostMeetingByUser(code, userId);
    if (meeting.isClosed()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Meeting is already closed");
    }
    String normalized = Invitation.normalizeEmail(email);
    Optional<Invitation> existing = meetingRepository.findInvitationByEmail(meeting.id(), normalized);
    if (existing.isPresent()) {
      return toView(existing.get());
    }
    Invitation invitation =
        meetingRepository.saveInvitation(
            Invitation.of(meeting.id(), normalized, clock.instant()));
    invitationMailer.send(
        invitation.email(),
        meeting.title(),
        meeting.publicCode(),
        meeting.scheduledStartAt(),
        meeting.scheduledEndAt());
    return toView(invitation);
  }

  @Transactional(readOnly = true)
  public MeetingView get(String code) {
    Meeting meeting =
        meetingRepository
            .findByPublicCode(normalizeCode(code))
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    return new MeetingView(
        meeting.publicCode(),
        meeting.title(),
        meeting.status(),
        meeting.scheduledStartAt(),
        meeting.scheduledEndAt(),
        meeting.notesEnabled(),
        meeting.assistantEnabled(),
        meeting.createdAt());
  }

  @Transactional(readOnly = true)
  public List<MyMeetingView> myMeetings(UUID userId, MeetingStatus status) {
    String email =
        userDirectory
            .findEmail(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    Set<UUID> hostedIds = new HashSet<>(participantDirectory.findHostedMeetingIds(userId));
    Set<UUID> allIds = new HashSet<>(hostedIds);
    meetingRepository
        .findInvitationsByEmail(email)
        .forEach(invitation -> allIds.add(invitation.meetingId()));
    return meetingRepository.findByIds(allIds).stream()
        .filter(meeting -> status == null || meeting.status() == status)
        .sorted((first, second) -> sortTime(second).compareTo(sortTime(first)))
        .map(
            meeting ->
                new MyMeetingView(
                    meeting.publicCode(),
                    meeting.title(),
                    meeting.status(),
                    meeting.scheduledStartAt(),
                    meeting.scheduledEndAt(),
                    meeting.createdAt(),
                    hostedIds.contains(meeting.id()) ? Relation.HOST : Relation.INVITED))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<InvitationView> invitations(String code, UUID userId) {
    Meeting meeting = requireHostMeetingByUser(code, userId);
    return meetingRepository.findInvitations(meeting.id()).stream()
            .map(MeetingService::toView)
            .toList();
  }

  @Transactional
  public void removeInvitation(String code, UUID userId, UUID invitationId) {
    Meeting meeting = requireHostMeetingByUser(code, userId);
    Invitation invitation =
            meetingRepository
                    .findInvitation(meeting.id(), invitationId)
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
    meetingRepository.deleteInvitation(invitation.id());
  }

  @Transactional
  public void endSession(String code, UUID participantId) {
    sessionService.endActiveSession(requireHostMeeting(code, participantId));
  }

  @Transactional
  public MeetingInfo end(String code, UUID participantId) {
    Meeting meeting = requireHostMeeting(code, participantId);
    if (meeting.status() == MeetingStatus.ENDED) {
      return toInfo(meeting);
    }
    if (meeting.status() == MeetingStatus.CANCELLED) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Meeting was cancelled");
    }
    sessionService.endActiveSession(meeting);
    return toInfo(meetingRepository.save(meeting.ended()));
  }

  @Transactional(readOnly = true)
  public Meeting requireHostMeeting(String code, UUID participantId) {
    Meeting meeting =
        meetingRepository
            .findByPublicCode(normalizeCode(code))
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    participantDirectory.requireHost(meeting.id(), participantId);
    return meeting;
  }
  @Transactional(readOnly = true)
  public Meeting requireHostMeetingByUser(String code, UUID userId) {
    Meeting meeting =
            meetingRepository
                    .findByPublicCode(normalizeCode(code))
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    participantDirectory.requireHostByUser(meeting.id(), userId);
    return meeting;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<MeetingInfo> findById(UUID meetingId) {
    return meetingRepository.findById(meetingId).map(MeetingService::toInfo);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<MeetingInfo> findByPublicCode(String publicCode) {
    return meetingRepository.findByPublicCode(normalizeCode(publicCode)).map(MeetingService::toInfo);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<MeetingInfo> findByMediaRoomId(String mediaRoomId) {
    return meetingRepository.findByMediaRoomId(mediaRoomId).map(MeetingService::toInfo);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> findActiveSessionId(UUID meetingId) {
    return sessionService.findActiveSessionId(meetingId);
  }

  @Override
  @Transactional
  public void update(
      UUID meetingId, Boolean captionsEnabled, Boolean notesEnabled, Boolean assistantEnabled) {
    Meeting meeting =
        meetingRepository
            .findById(meetingId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    meetingRepository.save(meeting.withSettings(captionsEnabled, notesEnabled, assistantEnabled));
  }

  private static Instant sortTime(Meeting meeting) {
    return meeting.scheduledStartAt() != null ? meeting.scheduledStartAt() : meeting.createdAt();
  }

  static String normalizeCode(String code) {
    return code == null ? "" : code.strip().toLowerCase(Locale.ROOT);
  }

  private static MeetingInfo toInfo(Meeting meeting) {
    return new MeetingInfo(
        meeting.id(),
        meeting.publicCode(),
        meeting.title(),
        meeting.status(),
        meeting.scheduledStartAt(),
        meeting.scheduledEndAt(),
        meeting.mediaRoomId(),
        meeting.captionsEnabled(),
        meeting.notesEnabled(),
        meeting.assistantEnabled());
  }

  private static InvitationView toView(Invitation invitation) {
    return new InvitationView(invitation.id(), invitation.email(), invitation.createdAt());
  }

  private static void requireStatus(Meeting meeting, MeetingStatus expected, String message) {
    if (meeting.status() != expected) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
  }

  private void validateSchedule(Instant start, Instant end) {
    if (start == null || end == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start and end time are required");
    }
    if (!end.isAfter(start)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End time must be after start time");
    }
    if (!start.isAfter(clock.instant())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start time must be in the future");
    }
  }

  private static String requireTitle(String title) {
    if (title == null || title.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
    }
    return title;
  }

  private static String newPublicCode() {
    return "gm-" + randomChunk() + "-" + randomChunk();
  }

  private static String randomChunk() {
    StringBuilder chunk = new StringBuilder();
    for (int i = 0; i < 4; i++) {
      chunk.append(CODE_ALPHABET.charAt(ThreadLocalRandom.current().nextInt(CODE_ALPHABET.length())));
    }
    return chunk.toString();
  }
}
