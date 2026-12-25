package com.codequest.backend.leaderboard;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the leaderboard module. */
@Service
public class LeaderboardService {

	public static final int MAX_PAGE_SIZE = 100;
	public static final int DEFAULT_PAGE_SIZE = 20;

	private final LeaderboardRepository repo;
	private final Clock clock;

	LeaderboardService(LeaderboardRepository repo, Clock clock) {
		this.repo = repo;
		this.clock = clock;
	}

	/** One consistent snapshot: the page, the total and the caller's rank are read in a single transaction. */
	@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
	public LeaderboardPage page(LeaderboardScope scope, int page, int size, UUID me) {
		if (page < 0) {
			throw new InvalidLeaderboardQueryException("page must be 0 or more");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new InvalidLeaderboardQueryException("size must be between 1 and " + MAX_PAGE_SIZE);
		}
		long offset = (long) page * size;

		if (scope == LeaderboardScope.ALL_TIME) {
			List<LeaderboardRepository.Row> rows = repo.allTimePage(size, offset);
			long above = rows.isEmpty() ? 0 : repo.countAllTimeAbove(rows.get(0).score());
			return new LeaderboardPage("all-time", null, page, size, repo.countAllTime(),
					entries(rows, offset, above, me),
					repo.allTimeRankOf(me).map(LeaderboardService::mine).orElse(null));
		}

		LocalDate today = LocalDate.now(clock);
		Optional<UUID> event = repo.eventId(today);
		if (event.isEmpty()) {
			return new LeaderboardPage("daily", today, page, size, 0, List.of(), null);
		}
		UUID eventId = event.get();
		List<LeaderboardRepository.Row> rows = repo.dailyPage(eventId, size, offset);
		long above = rows.isEmpty() ? 0 : repo.countDailyAbove(eventId, rows.get(0).score());
		return new LeaderboardPage("daily", today, page, size, repo.countDaily(eventId),
				entries(rows, offset, above, me),
				repo.dailyRankOf(eventId, me).map(LeaderboardService::mine).orElse(null));
	}

	private static MyRank mine(LeaderboardRepository.MyRankRow row) {
		return new MyRank(row.rank(), row.score());
	}

	/**
	 * Rows arrive best first, so a row that scores less than the one before it ranks at its own position, and a row
	 * that ties with the one before it shares that rank. Only the first row needs a count: ties may reach back
	 * across the page boundary.
	 */
	private static List<LeaderboardEntry> entries(List<LeaderboardRepository.Row> rows, long offset,
			long aboveFirst, UUID me) {
		List<LeaderboardEntry> result = new ArrayList<>(rows.size());
		int rank = 0;
		for (int i = 0; i < rows.size(); i++) {
			LeaderboardRepository.Row r = rows.get(i);
			if (i == 0) {
				rank = (int) aboveFirst + 1;
			}
			else if (r.score() != rows.get(i - 1).score()) {
				rank = (int) offset + i + 1;
			}
			result.add(new LeaderboardEntry(rank, r.username(), r.score(), r.level(), r.playerId().equals(me)));
		}
		return result;
	}
}
