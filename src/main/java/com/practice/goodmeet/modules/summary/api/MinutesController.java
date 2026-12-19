package com.practice.goodmeet.modules.summary.api;

import com.practice.goodmeet.modules.summary.application.MinutesService;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/meetings/{code}/minutes")
class MinutesController {

  private final MinutesService minutesService;

  MinutesController(MinutesService minutesService) {
    this.minutesService = minutesService;
  }

  @RequirePermission("minutes.generate")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  MinutesService.MinutesView generate(
      @PathVariable String code, @RequestHeader(ApiHeaders.USER_ID) UUID userId) {
    return minutesService.generate(code, userId);
  }

  @RequirePermission("minutes.view")
  @GetMapping("/latest")
  MinutesService.MinutesView latest(
      @PathVariable String code, @RequestHeader(ApiHeaders.USER_ID) UUID userId) {
    return minutesService.latest(code, userId);
  }

  @RequirePermission("minutes.view")
  @GetMapping
  List<MinutesService.MinutesView> history(
      @PathVariable String code, @RequestHeader(ApiHeaders.USER_ID) UUID userId) {
    return minutesService.history(code, userId);
  }
}
