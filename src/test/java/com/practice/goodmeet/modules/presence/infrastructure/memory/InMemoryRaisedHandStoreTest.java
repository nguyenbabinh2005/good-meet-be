package com.practice.goodmeet.modules.presence.infrastructure.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryRaisedHandStoreTest {

  private final InMemoryRaisedHandStore store = new InMemoryRaisedHandStore();
  private final UUID meetingId = UUID.randomUUID();
  private final UUID first = UUID.randomUUID();
  private final UUID second = UUID.randomUUID();

  @Test
  void raiseReturnsTrueWhenHandWasDown() {
    assertThat(store.raise(meetingId, first)).isTrue();
  }

  @Test
  void raiseReturnsFalseWhenHandIsAlreadyRaised() {
    store.raise(meetingId, first);

    assertThat(store.raise(meetingId, first)).isFalse();
    assertThat(store.findByMeeting(meetingId)).containsExactly(first);
  }

  @Test
  void findByMeetingKeepsOrderOfRaising() {
    store.raise(meetingId, second);
    store.raise(meetingId, first);

    assertThat(store.findByMeeting(meetingId)).containsExactly(second, first);
  }

  @Test
  void findByMeetingIsEmptyForUnknownMeeting() {
    assertThat(store.findByMeeting(UUID.randomUUID())).isEmpty();
  }

  @Test
  void findByMeetingReturnsImmutableSnapshot() {
    store.raise(meetingId, first);

    List<UUID> snapshot = store.findByMeeting(meetingId);
    store.raise(meetingId, second);

    assertThat(snapshot).containsExactly(first);
    assertThatThrownBy(() -> snapshot.add(UUID.randomUUID()))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void lowerReturnsTrueAndRemovesRaisedHand() {
    store.raise(meetingId, first);
    store.raise(meetingId, second);

    assertThat(store.lower(meetingId, first)).isTrue();
    assertThat(store.findByMeeting(meetingId)).containsExactly(second);
  }

  @Test
  void lowerReturnsFalseWhenHandWasNotRaised() {
    store.raise(meetingId, first);

    assertThat(store.lower(meetingId, second)).isFalse();
    assertThat(store.findByMeeting(meetingId)).containsExactly(first);
  }

  @Test
  void lowerReturnsFalseForUnknownMeeting() {
    assertThat(store.lower(UUID.randomUUID(), first)).isFalse();
  }

  @Test
  void raisingAgainAfterLoweringPutsHandAtEnd() {
    store.raise(meetingId, first);
    store.raise(meetingId, second);
    store.lower(meetingId, first);
    store.raise(meetingId, first);

    assertThat(store.findByMeeting(meetingId)).containsExactly(second, first);
  }

  @Test
  void meetingsAreIndependent() {
    UUID otherMeeting = UUID.randomUUID();
    store.raise(meetingId, first);
    store.raise(otherMeeting, first);

    store.lower(meetingId, first);

    assertThat(store.findByMeeting(meetingId)).isEmpty();
    assertThat(store.findByMeeting(otherMeeting)).containsExactly(first);
  }

  @Test
  void clearRemovesAllHandsOfMeeting() {
    store.raise(meetingId, first);
    store.raise(meetingId, second);

    store.clear(meetingId);

    assertThat(store.findByMeeting(meetingId)).isEmpty();
    assertThat(store.raise(meetingId, first)).isTrue();
  }

  @Test
  void clearDoesNotAffectOtherMeetings() {
    UUID otherMeeting = UUID.randomUUID();
    store.raise(otherMeeting, first);

    store.clear(meetingId);

    assertThat(store.findByMeeting(otherMeeting)).containsExactly(first);
  }

  @Test
  void clearOnUnknownMeetingDoesNothing() {
    store.clear(UUID.randomUUID());

    assertThat(store.findByMeeting(meetingId)).isEmpty();
  }
}
