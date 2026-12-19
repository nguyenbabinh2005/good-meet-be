package com.practice.goodmeet.shared.infrastructure;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.contract.RbacAuthorizer;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

class PermissionInterceptorTest {

  static class SampleController {
    @RequirePermission("meetings.manage")
    public void protectedAction() {}

    public void publicAction() {}
  }

  private final RbacAuthorizer rbacAuthorizer = mock(RbacAuthorizer.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final PermissionInterceptor interceptor =
      new PermissionInterceptor(rbacAuthorizer, participantDirectory);

  @Test
  void allowsPublicEndpointWithoutHeaders() throws Exception {
    HandlerMethod handler =
        new HandlerMethod(new SampleController(), SampleController.class.getMethod("publicAction"));
    assertThat(
            interceptor.preHandle(
                new MockHttpServletRequest(), new MockHttpServletResponse(), handler))
        .isTrue();
  }

  @Test
  void rejectsMissingAuthHeaderWithUnauthorized() throws Exception {
    HandlerMethod handler =
        new HandlerMethod(
            new SampleController(), SampleController.class.getMethod("protectedAction"));

    assertStatus(
        () ->
            interceptor.preHandle(
                new MockHttpServletRequest(), new MockHttpServletResponse(), handler),
        HttpStatus.UNAUTHORIZED);
  }

  @Test
  void allowsUserWithRequiredPermission() throws Exception {
    UUID userId = UUID.randomUUID();
    when(rbacAuthorizer.hasPermission(userId, "meetings.manage")).thenReturn(true);

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(ApiHeaders.USER_ID, userId.toString());
    HandlerMethod handler =
        new HandlerMethod(
            new SampleController(), SampleController.class.getMethod("protectedAction"));

    assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler)).isTrue();
  }

  @Test
  void rejectsUserWithoutRequiredPermissionWithForbidden() throws Exception {
    UUID userId = UUID.randomUUID();
    when(rbacAuthorizer.hasPermission(userId, "meetings.manage")).thenReturn(false);

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(ApiHeaders.USER_ID, userId.toString());
    HandlerMethod handler =
        new HandlerMethod(
            new SampleController(), SampleController.class.getMethod("protectedAction"));

    assertStatus(
        () -> interceptor.preHandle(request, new MockHttpServletResponse(), handler),
        HttpStatus.FORBIDDEN);
  }

  @Test
  void resolvesGuestParticipantToGuestRole() throws Exception {
    UUID participantId = UUID.randomUUID();
    ParticipantInfo guest =
        new ParticipantInfo(
            participantId, UUID.randomUUID(), null, "Guest", ParticipantRole.GUEST, "guest-1");
    when(participantDirectory.findById(participantId)).thenReturn(Optional.of(guest));
    when(rbacAuthorizer.roleHasPermission("GUEST", "meetings.manage")).thenReturn(false);

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(ApiHeaders.PARTICIPANT_ID, participantId.toString());
    HandlerMethod handler =
        new HandlerMethod(
            new SampleController(), SampleController.class.getMethod("protectedAction"));

    assertStatus(
        () -> interceptor.preHandle(request, new MockHttpServletResponse(), handler),
        HttpStatus.FORBIDDEN);
  }
}
