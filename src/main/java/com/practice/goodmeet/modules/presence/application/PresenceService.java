package com.practice.goodmeet.modules.presence.application;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.presence.domain.RaisedHandStore;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PresenceService {

  private static final int MAX_EMOJI_LENGTH = 20;

  public record RaisedHand(UUID participantId, String displayName) {}

  public record HandsChanged(
      UUID meetingId, UUID participantId, boolean raised, List<RaisedHand> raisedParticipants) {}

  public record Hands(UUID meetingId, List<RaisedHand> raisedParticipants) {}

  public record Reaction(UUID meetingId, UUID participantId, String displayName, String emoji) {}

  private final RaisedHandStore raisedHandStore;
  private final MeetingLookup meetingLookup;
  private final ParticipantDirectory participantDirectory;

  PresenceService(
      RaisedHandStore raisedHandStore,
      MeetingLookup meetingLookup,
      ParticipantDirectory participantDirectory) {
    this.raisedHandStore = raisedHandStore;
    this.meetingLookup = meetingLookup;
    this.participantDirectory = participantDirectory;
  }

  public Hands hands(String code, UUID participantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireMember(meeting.id(), participantId);
    return new Hands(meeting.id(), raisedHands(meeting.id()));
  }

  public Optional<HandsChanged> setHand(String code, UUID participantId, boolean raised) {
    MeetingInfo meeting = findMeeting(code);
    ParticipantInfo participant = participantDirectory.requireMember(meeting.id(), participantId);
    return change(meeting.id(), participant.id(), raised);
  }

  public Optional<HandsChanged> lowerHand(
      String code, UUID hostParticipantId, UUID targetParticipantId) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHost(meeting.id(), hostParticipantId);
    ParticipantInfo target =
        participantDirectory
            .findById(targetParticipantId)
            .filter(participant -> participant.meetingId().equals(meeting.id()))
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Participant not found"));
    return change(meeting.id(), target.id(), false);
  }

  public Reaction react(String code, UUID participantId, String emoji) {
    MeetingInfo meeting = findMeeting(code);
    ParticipantInfo participant = participantDirectory.requireMember(meeting.id(), participantId);
    if (emoji == null || emoji.isBlank() || emoji.strip().length() > MAX_EMOJI_LENGTH) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reaction is invalid");
    }
    return new Reaction(meeting.id(), participant.id(), participant.displayName(), emoji.strip());
  }

  @EventListener
  public void onSessionEnded(MeetingSessionEndedEvent event) {
    raisedHandStore.clear(event.meetingId());
  }

  private Optional<HandsChanged> change(UUID meetingId, UUID participantId, boolean raised) {
    boolean changed =
        raised
            ? raisedHandStore.raise(meetingId, participantId)
            : raisedHandStore.lower(meetingId, participantId);
    if (!changed) {
      return Optional.empty();
    }
    return Optional.of(new HandsChanged(meetingId, participantId, raised, raisedHands(meetingId)));
  }

  private List<RaisedHand> raisedHands(UUID meetingId) {
    return raisedHandStore.findByMeeting(meetingId).stream()
        .map(participantDirectory::findById)
        .flatMap(Optional::stream)
        .map(participant -> new RaisedHand(participant.id(), participant.displayName()))
        .toList();
  }

  private MeetingInfo findMeeting(String code) {
    return meetingLookup
        .findByPublicCode(code)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
  }
}
