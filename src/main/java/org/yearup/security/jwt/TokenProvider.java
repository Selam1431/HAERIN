package org.yearup.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.stream.Collectors;

/**
 * Creates and checks JSON Web Tokens. A token holds the username, the roles
 * and an expiration date, and is signed with HS512, so a changed token is
 * rejected.
 *
 * <p>The server stores no sessions. As a result, a token stays valid until it
 * expires, and a changed role applies only after the next sign-in.
 */
@Component
public class TokenProvider implements InitializingBean
{

    private final Logger logger = LoggerFactory.getLogger(TokenProvider.class);

    private static final String AUTHORITIES_KEY = "auth";

    private final String secret;
    private final long tokenTimeout;

    private SecretKey key;


    public TokenProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.token-timeout-seconds}") long tokenTimeoutSeconds)
    {
        this.secret = secret;
        this.tokenTimeout = tokenTimeoutSeconds * 1000;
    }

    /**
     * Builds the signing key from the Base64 secret when the application starts.
     * The application does not start if the secret is too short.
     */
    @Override
    public void afterPropertiesSet()
    {
        byte[] keyBytes = Decoders.BASE64.decode(secret);
        this.key = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Creates a signed token for a user who has just signed in.
     *
     * @param authentication the signed-in user and their roles
     * @param rememberMe     currently not used: every token has the same lifetime
     * @return the token
     */
    public String createToken(Authentication authentication, boolean rememberMe)
    {
        String authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));

        long now = (new Date()).getTime();
        Date expirationDate = new Date(now + this.tokenTimeout);

        return Jwts.builder()
                .subject(authentication.getName())
                .claim(AUTHORITIES_KEY, authorities)
                .signWith(key, Jwts.SIG.HS512)
                .expiration(expirationDate)
                .compact();
    }

    /**
     * Reads the user and the roles from a token. The database is not asked.
     *
     * @param token the token
     * @return the user, ready for Spring Security
     * @throws io.jsonwebtoken.JwtException if the signature is wrong or the token
     *         has expired
     */
    public Authentication getAuthentication(String token)
    {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Collection<? extends GrantedAuthority> authorities =
                Arrays.stream(claims.get(AUTHORITIES_KEY).toString().split(","))
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList());

        User principal = new User(claims.getSubject(), "", authorities);

        return new UsernamePasswordAuthenticationToken(principal, token, authorities);
    }

    /**
     * Checks the signature and the expiration date.
     *
     * @param authToken the token
     * @return {@code true} if the token can be trusted; {@code false} if it is
     *         malformed, expired or signed with another key
     */
    public boolean validateToken(String authToken)
    {
        try
        {
            Jwts.parser().verifyWith(key).build().parseSignedClaims(authToken);
            return true;
        }
        catch (io.jsonwebtoken.JwtException | IllegalArgumentException e)
        {
            logger.info("Token Invalid.");
            logger.trace("Token Invalid trace: {}.", e.toString());
        }
        return false;
    }
}
