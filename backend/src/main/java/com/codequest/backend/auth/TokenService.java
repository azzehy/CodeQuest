package com.codequest.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import com.codequest.backend.player.PlayerProfile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TokenService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final JwtEncoder jwtEncoder;
	private final AuthProperties props;
	private final RefreshTokenRepository refreshTokens;

	TokenService(JwtEncoder jwtEncoder, AuthProperties props, RefreshTokenRepository refreshTokens) {
		this.jwtEncoder = jwtEncoder;
		this.props = props;
		this.refreshTokens = refreshTokens;
	}

	/** Issues a fresh access token and a new refresh token for the player. */
	@Transactional
	AuthResponse issue(PlayerProfile player) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.subject(player.id().toString())
				.issuedAt(now)
				.expiresAt(now.plus(props.accessTtl()))
				.claim("role", player.role().name())
				.build();
		String access = jwtEncoder.encode(
				JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

		byte[] raw = new byte[32];
		RANDOM.nextBytes(raw);
		String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
		refreshTokens.save(new RefreshToken(player.id(), hash(refresh), now.plus(props.refreshTtl())));

		return new AuthResponse(access, refresh, "Bearer", props.accessTtl().toSeconds());
	}

	/**
	 * Consumes a refresh token (single use) and returns the player it belonged to.
	 * Presenting an already-used token is treated as theft: every token of that player is revoked.
	 */
	@Transactional(noRollbackFor = InvalidTokenException.class)
	java.util.UUID consume(String presented) {
		RefreshToken token = refreshTokens.findByTokenHash(hash(presented))
				.orElseThrow(InvalidTokenException::new);
		if (token.isRevoked()) {
			refreshTokens.revokeAllForPlayer(token.getPlayerId());
			throw new InvalidTokenException();
		}
		if (token.isExpired(Instant.now())) {
			throw new InvalidTokenException();
		}
		token.revoke();
		return token.getPlayerId();
	}

	/** Revokes a single refresh token; unknown tokens are ignored so logout is idempotent. */
	@Transactional
	void revoke(String presented) {
		refreshTokens.findByTokenHash(hash(presented)).ifPresent(RefreshToken::revoke);
	}

	private static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
