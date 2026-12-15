package com.practice.goodmeet.modules.meeting.infrastructure.memory;

import static org.assertj.core.api.Assertions.assertThat;

import com.practice.goodmeet.modules.meeting.domain.JoinRequest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryJoinRequestStoreTest {

  private static final Instant T1 = Instant.parse("2026-01-01T00:00:01Z");
  private static final Instant T2 = Instant.parse("2026-01-01T00:00:02Z");
  private static final Instant T3 = Instant.parse("2026-01-01T00:00:03Z");

  private final InMemoryJoinRequestStore store = new InMemoryJoinRequestStore();
  private final UUID meetingId = UUID.randomUUID();

  @Test
  void saveReturnsTheSameRequest() {
    JoinRequest request = JoinRequest.of(meetingId, null, "Khách", T1);

    assertThat(store.save(request)).isSameAs(request);
  }

  @Test
  void findByIdReturnsSavedRequest() {
    JoinRequest request = store.save(JoinRequest.of(meetingId, null, "Khách", T1));

    assertThat(store.findById(request.id())).contains(request);
  }

  @Test
  void findByIdIsEmptyForUnknownRequest() {
    assertThat(store.findById(UUID.randomUUID())).isEmpty();
  }

  @Test
  void saveWithSameIdReplacesRequest() {
    JoinRequest original = store.save(JoinRequest.of(meetingId, null, "Khách", T1));
    JoinRequest replacement =
        new JoinRequest(original.id(), meetingId, null, "Tên mới", T2);

    store.save(replacement);

    assertThat(store.findById(original.id())).contains(replacement);
    assertThat(store.findByMeeting(meetingId)).containsExactly(replacement);
  }

  @Test
  void findByMeetingSortsByRequestTime() {
    JoinRequest late = store.save(JoinRequest.of(meetingId, null, "Muộn", T3));
    JoinRequest early = store.save(JoinRequest.of(meetingId, null, "Sớm", T1));
    JoinRequest middle = store.save(JoinRequest.of(meetingId, null, "Giữa", T2));

    assertThat(store.findByMeeting(meetingId)).containsExactly(early, middle, late);
  }

  @Test
  void findByMeetingReturnsOnlyRequestsOfThatMeeting() {
    JoinRequest mine = store.save(JoinRequest.of(meetingId, null, "Của tôi", T1));
    store.save(JoinRequest.of(UUID.randomUUID(), null, "Của người khác", T1));

    assertThat(store.findByMeeting(meetingId)).containsExactly(mine);
  }

  @Test
  void findByMeetingIsEmptyForUnknownMeeting() {
    assertThat(store.findByMeeting(UUID.randomUUID())).isEmpty();
  }

  @Test
  void deleteByIdRemovesRequest() {
    JoinRequest request = store.save(JoinRequest.of(meetingId, null, "Khách", T1));

    store.deleteById(request.id());

    assertThat(store.findById(request.id())).isEmpty();
    assertThat(store.findByMeeting(meetingId)).isEmpty();
  }

  @Test
  void deleteByIdKeepsOtherRequests() {
    JoinRequest removed = store.save(JoinRequest.of(meetingId, null, "A", T1));
    JoinRequest kept = store.save(JoinRequest.of(meetingId, null, "B", T2));

    store.deleteById(removed.id());

    assertThat(store.findByMeeting(meetingId)).containsExactly(kept);
  }

  @Test
  void deleteByIdOfUnknownRequestDoesNothing() {
    JoinRequest request = store.save(JoinRequest.of(meetingId, null, "Khách", T1));

    store.deleteById(UUID.randomUUID());

    assertThat(store.findById(request.id())).contains(request);
  }
}
