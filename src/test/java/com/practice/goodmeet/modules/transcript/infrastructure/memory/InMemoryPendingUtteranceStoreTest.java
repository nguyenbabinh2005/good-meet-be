package com.practice.goodmeet.modules.transcript.infrastructure.memory;

import static org.assertj.core.api.Assertions.assertThat;

import com.practice.goodmeet.modules.transcript.domain.PendingUtterance;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryPendingUtteranceStoreTest {

  private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant T1 = T0.plusSeconds(1);
  private static final Instant T5 = T0.plusSeconds(5);
  private static final Instant T10 = T0.plusSeconds(10);

  private final InMemoryPendingUtteranceStore store = new InMemoryPendingUtteranceStore();
  private final UUID meetingId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final UUID speakerId = UUID.randomUUID();

  private PendingUtterance fragment(UUID meeting, UUID speaker, String language, String text, Instant at) {
    return PendingUtterance.start(meeting, sessionId, speaker, "An", language, text, at);
  }

  @Test
  void removeIdleOnEmptyStoreReturnsNothing() {
    assertThat(store.removeIdle(T10)).isEmpty();
  }

  @Test
  void removeIdleReturnsUtteranceReceivedBeforeCutoff() {
    store.append(fragment(meetingId, speakerId, "vi", "xin chào", T0));

    List<PendingUtterance> removed = store.removeIdle(T5);

    assertThat(removed).hasSize(1);
    assertThat(removed.get(0).content()).isEqualTo("xin chào");
  }

  @Test
  void removeIdleKeepsUtteranceReceivedAtOrAfterCutoff() {
    store.append(fragment(meetingId, speakerId, "vi", "xin chào", T5));

    assertThat(store.removeIdle(T5)).isEmpty();
    assertThat(store.removeIdle(T1)).isEmpty();
    assertThat(store.removeIdle(T10)).hasSize(1);
  }

  @Test
  void removeIdleRemovesEachUtteranceOnlyOnce() {
    store.append(fragment(meetingId, speakerId, "vi", "xin chào", T0));

    assertThat(store.removeIdle(T10)).hasSize(1);
    assertThat(store.removeIdle(T10)).isEmpty();
  }

  @Test
  void appendMergesFragmentsOfSameSpeaker() {
    store.append(fragment(meetingId, speakerId, "vi", "xin", T0));
    store.append(fragment(meetingId, speakerId, null, "chào", T1));

    List<PendingUtterance> removed = store.removeIdle(T10);

    assertThat(removed).hasSize(1);
    assertThat(removed.get(0).content()).isEqualTo("xin chào");
    assertThat(removed.get(0).language()).isEqualTo("vi");
    assertThat(removed.get(0).firstSpokenAt()).isEqualTo(T0);
    assertThat(removed.get(0).lastReceivedAt()).isEqualTo(T1);
  }

  @Test
  void appendSkipsConsecutiveDuplicateFragment() {
    store.append(fragment(meetingId, speakerId, "vi", "Xin chào", T0));
    store.append(fragment(meetingId, speakerId, "vi", "xin chào", T1));

    List<PendingUtterance> removed = store.removeIdle(T10);

    assertThat(removed.get(0).parts()).containsExactly("Xin chào");
    assertThat(removed.get(0).lastReceivedAt()).isEqualTo(T1);
  }

  @Test
  void appendDelaysIdleRemovalOfMergedUtterance() {
    store.append(fragment(meetingId, speakerId, "vi", "xin", T0));
    store.append(fragment(meetingId, speakerId, "vi", "chào", T5));

    assertThat(store.removeIdle(T1)).isEmpty();
    assertThat(store.removeIdle(T10)).hasSize(1);
  }

  @Test
  void appendKeepsSpeakersSeparate() {
    UUID other = UUID.randomUUID();
    store.append(fragment(meetingId, speakerId, "vi", "một", T0));
    store.append(fragment(meetingId, other, "vi", "hai", T0));

    List<PendingUtterance> removed = store.removeIdle(T10);

    assertThat(removed).extracting(PendingUtterance::content).containsExactlyInAnyOrder("một", "hai");
  }

  @Test
  void removeIdleOnlyRemovesIdleSpeakers() {
    UUID other = UUID.randomUUID();
    store.append(fragment(meetingId, speakerId, "vi", "cũ", T0));
    store.append(fragment(meetingId, other, "vi", "mới", T10));

    List<PendingUtterance> removed = store.removeIdle(T5);

    assertThat(removed).extracting(PendingUtterance::content).containsExactly("cũ");
    assertThat(store.removeIdle(T10.plusSeconds(1)))
        .extracting(PendingUtterance::content)
        .containsExactly("mới");
  }

  @Test
  void removeByMeetingRemovesOnlyThatMeeting() {
    UUID otherMeeting = UUID.randomUUID();
    UUID otherSpeaker = UUID.randomUUID();
    store.append(fragment(meetingId, speakerId, "vi", "của tôi", T0));
    store.append(fragment(otherMeeting, otherSpeaker, "vi", "của người khác", T0));

    List<PendingUtterance> removed = store.removeByMeeting(meetingId);

    assertThat(removed).extracting(PendingUtterance::content).containsExactly("của tôi");
    assertThat(store.removeIdle(T10))
        .extracting(PendingUtterance::content)
        .containsExactly("của người khác");
  }

  @Test
  void removeByMeetingRemovesEverySpeakerOfMeeting() {
    store.append(fragment(meetingId, speakerId, "vi", "một", T0));
    store.append(fragment(meetingId, UUID.randomUUID(), "vi", "hai", T0));

    assertThat(store.removeByMeeting(meetingId)).hasSize(2);
    assertThat(store.removeIdle(T10)).isEmpty();
  }

  @Test
  void removeByMeetingReturnsNothingForUnknownMeeting() {
    store.append(fragment(meetingId, speakerId, "vi", "một", T0));

    assertThat(store.removeByMeeting(UUID.randomUUID())).isEmpty();
    assertThat(store.removeIdle(T10)).hasSize(1);
  }

  @Test
  void removeByMeetingIgnoresIdleTime() {
    store.append(fragment(meetingId, speakerId, "vi", "vừa nói", T10));

    assertThat(store.removeByMeeting(meetingId)).hasSize(1);
  }
}
