package com.codequest.backend.daily;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.codequest.backend.challenge.ChallengeService;
import com.codequest.backend.challenge.Difficulty;
import com.codequest.backend.challenge.ChallengeStateException;
import com.codequest.backend.challenge.ChallengeStatus;
import com.codequest.backend.challenge.ChallengeSummary;
import com.codequest.backend.challenge.PlayerChallenge;
import com.codequest.backend.challenge.ValidationResult;
import com.codequest.backend.player.AttemptResult;
import com.codequest.backend.player.PlayerService;
import com.codequest.backend.scoring.ScoringService;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the daily module. All timing decisions use the server clock only. */
@Service
public class DailyService {

	private final DailyRepository repo;
	private final ChallengeService challenges;
	private final DailyProperties props;
	private final Clock clock;
	private final PlayerService players;
	private final MeterRegistry meters;

	DailyService(DailyRepository repo, ChallengeService challenges, DailyProperties props, Clock clock,
			PlayerService players, MeterRegistry meters) {
		this.meters = meters;
		this.repo = repo;
		this.challenges = challenges;
		this.props = props;
		this.clock = clock;
		this.players = players;
	}

	// ---- player flow ----

	/** Today's state for this player. Also finalizes a timed-out session, so it is not read-only. */
	@Transactional
	public DailyView today(UUID playerId) {
		DailyRepository.EventRow event = ensureEvent(LocalDate.now(clock));
		return view(playerId, event);
	}

	/** Starts the clock. Calling it again never resets the timer. */
	@Transactional
	public DailyView start(UUID playerId) {
		DailyRepository.EventRow event = ensureEvent(LocalDate.now(clock));
		if (repo.findSession(playerId, event.id()).isEmpty()) {
			ChallengeSummary summary = challenges.summary(event.challengeId());
			if (summary.status() != ChallengeStatus.PUBLISHED) {
				// An admin retired today's challenge before anyone began: nobody should start a dead one.
				throw new NoChallengeAvailableException();
			}
			Instant now = clock.instant();
			Instant expires = now.plus(props.limitFor(summary.difficulty()));
			repo.insertSession(new DailyRepository.SessionRow(UUID.randomUUID(), playerId, event.id(),
					event.challengeId(), now, expires));
		}
		return view(playerId, event);
	}

	/** Records the player's one answer, or a timeout if the deadline has passed. */
	@Transactional
	public DailyView answer(UUID playerId, String submitted) {
		DailyRepository.SessionRow session = repo.findOpenSession(playerId).orElseThrow(() -> {
			DailyRepository.EventRow event = ensureEvent(LocalDate.now(clock));
			boolean answered = repo.findSession(playerId, event.id()).isPresent();
			return new DailyStateException(answered
					? "You have already answered today's challenge"
					: "Start today's challenge before answering");
		});

		Instant now = clock.instant();
		boolean timedOut = now.isAfter(session.expiresAt().plus(props.grace()));
		// Past the deadline the submission is ignored entirely; checking "" only fetches the reveal data.
		ValidationResult checked = challenges.check(session.challengeId(), timedOut ? "" : submitted);
		boolean correct = !timedOut && checked.correct();

		DailyRepository.EventRow event = repo.findEventById(session.eventId()).orElseThrow();
		Difficulty difficulty = challenges.summary(session.challengeId()).difficulty();
		// Points come only from the server's own timestamps and the stored answer, never from the request.
		int points = ScoringService.score(difficulty, correct, Duration.between(session.startedAt(), now),
				props.limitFor(difficulty)).total();

		if (!repo.insertAnswer(session.id(), timedOut ? null : submitted, correct, timedOut, points, now)) {
			throw new DailyStateException("You have already answered today's challenge");
		}
		players.recordAttempt(playerId, new AttemptResult(event.date(), points, correct, !timedOut));
		meters.counter("codequest.daily.answers", "outcome", timedOut ? "timeout" : correct ? "correct" : "wrong")
				.increment();
		return view(playerId, event);
	}

	// ---- event management ----

	/** Makes sure the event for a date exists, picking a challenge if an admin did not schedule one. */
	@Transactional
	public void ensureEventFor(LocalDate date) {
		ensureEvent(date);
	}

	/** Schedules a published challenge for a future day, replacing any earlier choice for that day. */
	@Transactional
	public DailyEventView schedule(LocalDate date, UUID challengeId) {
		if (!date.isAfter(LocalDate.now(clock))) {
			throw new DailyStateException("Only future days can be scheduled");
		}
		ChallengeSummary summary = challenges.summary(challengeId);
		if (summary.status() != ChallengeStatus.PUBLISHED) {
			throw new ChallengeStateException("Only published challenges can be scheduled");
		}
		var existing = repo.findEventByDate(date);
		if (existing.isPresent()) {
			repo.replaceChallenge(existing.get().id(), challengeId);
		}
		else if (!repo.insertEvent(UUID.randomUUID(), date, challengeId)) {
			// Someone created that day between our read and write; their choice is replaced by ours.
			repo.replaceChallenge(repo.findEventByDate(date).orElseThrow().id(), challengeId);
		}
		return eventView(repo.findEventByDate(date).orElseThrow());
	}

	@Transactional(readOnly = true)
	public List<DailyEventView> events(LocalDate from, LocalDate to) {
		return repo.findEvents(from, to).stream().map(this::eventView).toList();
	}

	// ---- internals ----

	private DailyEventView eventView(DailyRepository.EventRow event) {
		ChallengeSummary s = challenges.summary(event.challengeId());
		return new DailyEventView(event.date(), s.id(), s.title(), s.category(), s.difficulty());
	}

	private DailyRepository.EventRow ensureEvent(LocalDate date) {
		var existing = repo.findEventByDate(date);
		if (existing.isPresent()) {
			return existing.get();
		}
		repo.insertEvent(UUID.randomUUID(), date, pickChallenge());
		// Either we created it or a concurrent request did; in both cases it exists now.
		return repo.findEventByDate(date).orElseThrow();
	}

	/** Prefers a published challenge that was never used; otherwise the one used longest ago. */
	private UUID pickChallenge() {
		List<UUID> published = challenges.publishedIds();
		if (published.isEmpty()) {
			throw new NoChallengeAvailableException();
		}
		Map<UUID, LocalDate> lastUsed = repo.lastUsedDates();
		List<UUID> unused = published.stream().filter(id -> !lastUsed.containsKey(id)).toList();
		List<UUID> pool = unused;
		if (unused.isEmpty()) {
			LocalDate oldest = published.stream().map(lastUsed::get).min(Comparator.naturalOrder()).orElseThrow();
			pool = published.stream().filter(id -> lastUsed.get(id).equals(oldest)).toList();
		}
		return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
	}

	private DailyView view(UUID playerId, DailyRepository.EventRow event) {
		ChallengeSummary summary = challenges.summary(event.challengeId());
		long limit = props.limitFor(summary.difficulty()).toSeconds();
		var session = repo.findSession(playerId, event.id());

		if (session.isEmpty()) {
			return new DailyView(event.date(), DailyState.NOT_STARTED, summary.category(), summary.difficulty(),
					summary.type(), limit, null, null, null, null);
		}

		DailyRepository.SessionRow s = session.get();
		var answer = repo.findAnswer(s.id());
		Instant now = clock.instant();

		if (answer.isEmpty() && now.isAfter(s.expiresAt().plus(props.grace()))) {
			// The clock ran out with no answer: record that, so the attempt is over and cannot be retried.
			if (repo.insertAnswer(s.id(), null, false, true, 0, now)) {
				players.recordAttempt(playerId, new AttemptResult(event.date(), 0, false, false));
				meters.counter("codequest.daily.answers", "outcome", "timeout").increment();
			}
			answer = repo.findAnswer(s.id());
		}

		PlayerChallenge challenge = challenges.playerChallenge(s.challengeId());
		if (answer.isEmpty()) {
			long remaining = Math.max(0, Duration.between(now, s.expiresAt()).toSeconds());
			return new DailyView(event.date(), DailyState.IN_PROGRESS, summary.category(), summary.difficulty(),
					summary.type(), limit, remaining, challenge.title(), challenge.content(), null);
		}

		DailyRepository.AnswerRow a = answer.get();
		ValidationResult reveal = challenges.check(s.challengeId(), "");
		DailyResult result = new DailyResult(a.correct(), a.timedOut(), a.points(), a.submittedAnswer(),
				reveal.correctAnswer(), reveal.explanation());
		return new DailyView(event.date(), DailyState.COMPLETED, summary.category(), summary.difficulty(),
				summary.type(), limit, null, challenge.title(), challenge.content(), result);
	}
}
