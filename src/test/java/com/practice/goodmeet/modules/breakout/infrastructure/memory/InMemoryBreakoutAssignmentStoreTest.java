package com.practice.goodmeet.modules.breakout.infrastructure.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryBreakoutAssignmentStoreTest {

  private final InMemoryBreakoutAssignmentStore store = new InMemoryBreakoutAssignmentStore();
  private final UUID roomA = UUID.randomUUID();
  private final UUID roomB = UUID.randomUUID();
  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();

  @Test
  void findRoomIsEmptyForUnassignedParticipant() {
    assertThat(store.findRoom(alice)).isEmpty();
  }

  @Test
  void assignMakesRoomFindable() {
    store.assign(alice, roomA);

    assertThat(store.findRoom(alice)).contains(roomA);
  }

  @Test
  void assignMovesParticipantFromPreviousRoom() {
    store.assign(alice, roomA);
    store.assign(alice, roomB);

    assertThat(store.findRoom(alice)).contains(roomB);
    assertThat(store.findParticipants(roomA)).isEmpty();
    assertThat(store.findParticipants(roomB)).containsExactly(alice);
  }

  @Test
  void unassignRemovesParticipantFromRoom() {
    store.assign(alice, roomA);

    store.unassign(alice);

    assertThat(store.findRoom(alice)).isEmpty();
    assertThat(store.findParticipants(roomA)).isEmpty();
  }

  @Test
  void unassignOfUnassignedParticipantDoesNothing() {
    store.assign(bob, roomA);

    store.unassign(alice);

    assertThat(store.findParticipants(roomA)).containsExactly(bob);
  }

  @Test
  void findParticipantsListsOnlyMembersOfRoom() {
    store.assign(alice, roomA);
    store.assign(bob, roomB);

    assertThat(store.findParticipants(roomA)).containsExactly(alice);
    assertThat(store.findParticipants(roomB)).containsExactly(bob);
  }

  @Test
  void findParticipantsListsEveryMemberOfRoom() {
    store.assign(alice, roomA);
    store.assign(bob, roomA);

    assertThat(store.findParticipants(roomA)).containsExactlyInAnyOrder(alice, bob);
  }

  @Test
  void findParticipantsIsEmptyForUnknownRoom() {
    assertThat(store.findParticipants(UUID.randomUUID())).isEmpty();
  }

  @Test
  void clearRoomUnassignsEveryMemberOfRoom() {
    store.assign(alice, roomA);
    store.assign(bob, roomA);

    store.clearRoom(roomA);

    assertThat(store.findRoom(alice)).isEmpty();
    assertThat(store.findRoom(bob)).isEmpty();
    assertThat(store.findParticipants(roomA)).isEmpty();
  }

  @Test
  void clearRoomKeepsMembersOfOtherRooms() {
    store.assign(alice, roomA);
    store.assign(bob, roomB);

    store.clearRoom(roomA);

    assertThat(store.findRoom(bob)).contains(roomB);
  }

  @Test
  void clearRoomOnUnknownRoomDoesNothing() {
    store.assign(alice, roomA);

    store.clearRoom(UUID.randomUUID());

    assertThat(store.findRoom(alice)).contains(roomA);
  }
}
