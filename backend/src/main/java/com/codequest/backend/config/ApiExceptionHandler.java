package com.codequest.backend.config;

import com.codequest.backend.auth.InvalidCredentialsException;
import com.codequest.backend.auth.InvalidTokenException;
import com.codequest.backend.challenge.ChallengeNotFoundException;
import com.codequest.backend.challenge.ChallengeStateException;
import com.codequest.backend.challenge.InvalidChallengeContentException;
import com.codequest.backend.challenge.SelfReviewException;
import com.codequest.backend.daily.DailyStateException;
import com.codequest.backend.daily.NoChallengeAvailableException;
import com.codequest.backend.leaderboard.InvalidLeaderboardQueryException;
import com.codequest.backend.player.PlayerConflictException;
import com.codequest.backend.player.PlayerNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps domain exceptions to RFC 9457 problem responses. Validation errors are handled by the base class (400). */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(PlayerConflictException.class)
	ProblemDetail conflict(PlayerConflictException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler({ InvalidCredentialsException.class, InvalidTokenException.class })
	ProblemDetail unauthorized(RuntimeException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
	}

	@ExceptionHandler(PlayerNotFoundException.class)
	ProblemDetail notFound(PlayerNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(InvalidChallengeContentException.class)
	ProblemDetail invalidContent(InvalidChallengeContentException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		problem.setProperty("problems", ex.getProblems());
		return problem;
	}

	@ExceptionHandler(ChallengeNotFoundException.class)
	ProblemDetail challengeNotFound(ChallengeNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(ChallengeStateException.class)
	ProblemDetail challengeState(ChallengeStateException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(SelfReviewException.class)
	ProblemDetail selfReview(SelfReviewException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
	}

	@ExceptionHandler(DailyStateException.class)
	ProblemDetail dailyState(DailyStateException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(NoChallengeAvailableException.class)
	ProblemDetail noChallenge(NoChallengeAvailableException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
	}

	@ExceptionHandler(InvalidLeaderboardQueryException.class)
	ProblemDetail badLeaderboardQuery(InvalidLeaderboardQueryException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
	}
}
