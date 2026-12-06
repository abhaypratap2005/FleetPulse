package com.ord.ordsystem.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT configuration bound from application properties under {@code fleetpulse.jwt.*}.
 * <p>
 * Example:
 * <pre>
 *   fleetpulse.jwt.secret=&lt;base64-encoded 256-bit key&gt;
 *   fleetpulse.jwt.access-token-expiry-seconds=900
 *   fleetpulse.jwt.refresh-token-expiry-seconds=604800
 *   fleetpulse.jwt.issuer=fleetpulse
 * </pre>
 */
@ConfigurationProperties(prefix = "fleetpulse.jwt")
public class JwtProperties {

    /** Base64-encoded HMAC-SHA-256 signing secret (min 256 bits). Inject via env var in production. */
    private String secret;

    /** Access token lifetime in seconds (default 15 minutes). */
    private long accessTokenExpirySeconds = 900;

    /** Refresh token lifetime in seconds (default 7 days). */
    private long refreshTokenExpirySeconds = 604_800;

    /** JWT issuer claim. */
    private String issuer = "fleetpulse";

    public String getSecret()                     { return secret; }
    public void setSecret(String secret)          { this.secret = secret; }

    public long getAccessTokenExpirySeconds()     { return accessTokenExpirySeconds; }
    public void setAccessTokenExpirySeconds(long v){ this.accessTokenExpirySeconds = v; }

    public long getRefreshTokenExpirySeconds()    { return refreshTokenExpirySeconds; }
    public void setRefreshTokenExpirySeconds(long v){ this.refreshTokenExpirySeconds = v; }

    public String getIssuer()                     { return issuer; }
    public void setIssuer(String issuer)          { this.issuer = issuer; }
}
