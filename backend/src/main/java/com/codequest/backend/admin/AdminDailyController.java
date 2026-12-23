package com.codequest.backend.admin;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.codequest.backend.daily.DailyEventView;
import com.codequest.backend.daily.DailyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets admins choose which published challenge runs on a future day. */
@RestController
@RequestMapping("/api/admin/daily")
class AdminDailyController {

	private final DailyService daily;
	private final Clock clock;

	AdminDailyController(DailyService daily, Clock clock) {
		this.daily = daily;
		this.clock = clock;
	}

	record ScheduleRequest(@NotNull LocalDate date, @NotNull UUID challengeId) {
	}

	@GetMapping
	List<DailyEventView> events(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		LocalDate start = from != null ? from : LocalDate.now(clock);
		LocalDate end = to != null ? to : start.plusDays(14);
		return daily.events(start, end);
	}

	@PostMapping
	DailyEventView schedule(@Valid @RequestBody ScheduleRequest request) {
		return daily.schedule(request.date(), request.challengeId());
	}
}
