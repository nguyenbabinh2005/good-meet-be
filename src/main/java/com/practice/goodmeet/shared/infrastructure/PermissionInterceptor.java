package com.practice.goodmeet.shared.infrastructure;

import com.practice.goodmeet.modules.identity.contract.RbacAuthorizer;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class PermissionInterceptor implements HandlerInterceptor {

  private static final String GUEST_ROLE = "GUEST";

  private final RbacAuthorizer rbacAuthorizer;
  private final ParticipantDirectory participantDirectory;

  public PermissionInterceptor(
      RbacAuthorizer rbacAuthorizer, ParticipantDirectory participantDirectory) {
    this.rbacAuthorizer = rbacAuthorizer;
    this.participantDirectory = participantDirectory;
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod handlerMethod)) {
      return true;
    }

    RequirePermission annotation = handlerMethod.getMethodAnnotation(RequirePermission.class);
    if (annotation == null) {
      annotation = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
    }
    if (annotation == null) {
      return true;
    }

    String requiredPermission = annotation.value();
    boolean allowed = checkCallerPermission(request, requiredPermission);
    if (!allowed) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Missing required permission: " + requiredPermission);
    }
    return true;
  }

  private boolean checkCallerPermission(HttpServletRequest request, String permission) {
    String userIdHeader = request.getHeader(ApiHeaders.USER_ID);
    if (userIdHeader != null && !userIdHeader.isBlank()) {
      UUID userId = parseUuid(userIdHeader, ApiHeaders.USER_ID);
      return rbacAuthorizer.hasPermission(userId, permission);
    }

    String participantIdHeader = request.getHeader(ApiHeaders.PARTICIPANT_ID);
    if (participantIdHeader != null && !participantIdHeader.isBlank()) {
      UUID participantId = parseUuid(participantIdHeader, ApiHeaders.PARTICIPANT_ID);
      ParticipantInfo participant =
          participantDirectory
              .findById(participantId)
              .orElseThrow(
                  () ->
                      new ResponseStatusException(
                          HttpStatus.UNAUTHORIZED, "Unknown participant: " + participantId));
      if (participant.userId() != null) {
        return rbacAuthorizer.hasPermission(participant.userId(), permission);
      }
      return rbacAuthorizer.roleHasPermission(GUEST_ROLE, permission);
    }

    throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "Authentication header required (" + ApiHeaders.USER_ID + " or " + ApiHeaders.PARTICIPANT_ID + ")");
  }

  private static UUID parseUuid(String raw, String headerName) {
    try {
      return UUID.fromString(raw.strip());
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Invalid UUID in header " + headerName);
    }
  }
}
