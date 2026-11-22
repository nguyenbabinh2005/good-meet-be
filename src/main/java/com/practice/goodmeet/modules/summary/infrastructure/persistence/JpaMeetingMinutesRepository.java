package com.practice.goodmeet.modules.summary.infrastructure.persistence;

import com.practice.goodmeet.modules.summary.domain.ActionItem;
import com.practice.goodmeet.modules.summary.domain.MeetingMinutes;
import com.practice.goodmeet.modules.summary.domain.MeetingMinutesRepository;
import com.practice.goodmeet.modules.summary.domain.MinutesContent;
import com.practice.goodmeet.modules.summary.domain.MinutesStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaMeetingMinutesRepository implements MeetingMinutesRepository {

  private static final String DISCUSSION_POINTS = "discussion_points";
  private static final String DECISIONS = "decisions";
  private static final String ACTION_ITEMS = "action_items";

  private final SpringDataMeetingMinutesRepository repository;

  JpaMeetingMinutesRepository(SpringDataMeetingMinutesRepository repository) {
    this.repository = repository;
  }

  @Override
  public MeetingMinutes save(MeetingMinutes minutes) {
    return toDomain(
        repository.save(
            new MeetingMinutesEntity(
                minutes.id(),
                minutes.meetingId(),
                minutes.sessionId(),
                minutes.status().name(),
                minutes.summaryText(),
                toJson(minutes.content()),
                minutes.errorMessage(),
                minutes.createdAt())));
  }

  @Override
  public boolean existsBySession(UUID sessionId) {
    return repository.existsBySessionId(sessionId);
  }

  @Override
  public Optional<MeetingMinutes> findLatestCompleted(UUID meetingId) {
    return repository
        .findFirstByMeetingIdAndStatusOrderByCreatedAtDesc(meetingId, MinutesStatus.COMPLETED.name())
        .map(JpaMeetingMinutesRepository::toDomain);
  }

  @Override
  public List<MeetingMinutes> findByMeeting(UUID meetingId) {
    return repository.findByMeetingIdOrderByCreatedAtDesc(meetingId).stream()
        .map(JpaMeetingMinutesRepository::toDomain)
        .toList();
  }

  private static Map<String, Object> toJson(MinutesContent content) {
    if (content == null) {
      return null;
    }
    List<Map<String, Object>> items = new ArrayList<>();
    for (ActionItem item : content.actionItems()) {
      Map<String, Object> map = new LinkedHashMap<>();
      map.put("assignee", item.assignee());
      map.put("task", item.task());
      map.put("deadline", item.deadline());
      items.add(map);
    }
    Map<String, Object> json = new LinkedHashMap<>();
    json.put(DISCUSSION_POINTS, content.discussionPoints());
    json.put(DECISIONS, content.decisions());
    json.put(ACTION_ITEMS, items);
    return json;
  }

  private static MinutesContent toContent(Map<String, Object> json) {
    if (json == null) {
      return null;
    }
    List<ActionItem> items = new ArrayList<>();
    for (Object raw : list(json.get(ACTION_ITEMS))) {
      Map<?, ?> map = (Map<?, ?>) raw;
      items.add(
          new ActionItem(
              text(map.get("assignee")), text(map.get("task")), text(map.get("deadline"))));
    }
    return new MinutesContent(
        strings(json.get(DISCUSSION_POINTS)), strings(json.get(DECISIONS)), items);
  }

  private static List<?> list(Object value) {
    return value instanceof List<?> list ? list : List.of();
  }

  private static List<String> strings(Object value) {
    return list(value).stream().map(item -> String.valueOf((Object) item)).toList();
  }

  private static String text(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private static MeetingMinutes toDomain(MeetingMinutesEntity entity) {
    return new MeetingMinutes(
        entity.getId(),
        entity.getMeetingId(),
        entity.getSessionId(),
        MinutesStatus.valueOf(entity.getStatus()),
        entity.getSummaryText(),
        toContent(entity.getContent()),
        entity.getErrorMessage(),
        entity.getCreatedAt());
  }
}
