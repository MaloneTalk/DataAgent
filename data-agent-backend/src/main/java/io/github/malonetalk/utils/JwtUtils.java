/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.utils;

import io.github.malonetalk.properties.SecondFactorProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Date;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 使用 HMAC 密钥签发和校验 JWT，承载用户 ID、会话版本与用途；权限由请求处理流程实时查询，不写入 token。
 *
 * <p>密钥来源环境变量 {@code JWT_SECRET}（须 ≥ 32 字节）；未配置或过短时启动期生成随机密钥并告警——
 * 此时重启会让所有已签发 token 失效，生产环境必须配置固定密钥。
 * 所有 token 必须声明用途，access、step-up 和 Passkey challenge 互相不接受，旧 token 不再兼容。
 */
@Component
@Slf4j
public class JwtUtils {

    public static final String PURPOSE_ACCESS = "access";
    public static final String PURPOSE_STEP_UP = "step_up";
    public static final String PURPOSE_PASSKEY_CHALLENGE = "passkey_challenge";

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long expirationMillis;
    private final long stepUpExpirationMillis;
    private final long challengeExpirationMillis;

    /** 按小时配置登录 token 有效期；step-up 与 Passkey challenge 有效期取自二次验证配置。 */
    public JwtUtils(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration-hours:24}") long expirationHours,
            SecondFactorProperties secondFactorProperties) {
        this.key = resolveKey(secret);
        this.expirationMillis = expirationHours * 3600_000L;
        this.stepUpExpirationMillis = secondFactorProperties.getStepUpTtl().toMillis();
        this.challengeExpirationMillis =
                secondFactorProperties.getPasskey().getChallengeTtl().toMillis();
    }

    /** 签发 access token；调用方须提供有效用户 ID。 */
    public String generate(Integer userId, int tokenVersion) {
        return generate(userId, tokenVersion, PURPOSE_ACCESS, expirationMillis);
    }

    /** 签发短时 step-up token，写入认证方式供敏感操作与因子管理区分恢复码权限。 */
    public String generateStepUp(Integer userId, int tokenVersion, String method) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("ver", tokenVersion)
                .claim("purpose", PURPOSE_STEP_UP)
                .claim("amr", method)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + stepUpExpirationMillis))
                .signWith(key)
                .compact();
    }

    /** 签发无状态 Passkey challenge token，绑定用户、会话版本、操作和挑战值。 */
    public String generatePasskeyChallenge(
            Integer userId, int tokenVersion, String challenge, String operation) {
        return generatePasskeyChallenge(
                userId, tokenVersion, challenge, operation, challengeExpirationMillis);
    }

    /** 签发指定有效期的 Passkey challenge token，供验证时校验原始挑战和操作。 */
    public String generatePasskeyChallenge(
            Integer userId, int tokenVersion, String challenge, String operation, long ttlMillis) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("ver", tokenVersion)
                .claim("purpose", PURPOSE_PASSKEY_CHALLENGE)
                .claim("challenge", challenge)
                .claim("operation", operation)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMillis))
                .signWith(key)
                .compact();
    }

    /** 验证签名、有效期和用途并解析 access token 用户与会话版本；无效返回 null。 */
    public TokenClaims parse(String token) {
        return parsePurpose(token, PURPOSE_ACCESS);
    }

    /** 验证签名、有效期、用途和认证方式并解析 step-up token；无效返回 null。 */
    public StepUpClaims parseStepUp(String token) {
        Claims claims = parseClaims(token, PURPOSE_STEP_UP);
        if (claims == null) {
            return null;
        }
        try {
            TokenClaims identity = identity(claims);
            if (identity == null) {
                return null;
            }
            String method = claims.get("amr", String.class);
            if (method == null || method.isBlank()) {
                return null;
            }
            return new StepUpClaims(identity.userId(), identity.tokenVersion(), method);
        } catch (Exception e) {
            return null;
        }
    }

    /** 验证签名、有效期和用途并解析 Passkey challenge；无效或缺少挑战声明返回 null。 */
    public PasskeyChallengeClaims parsePasskeyChallenge(String token) {
        Claims claims = parseClaims(token, PURPOSE_PASSKEY_CHALLENGE);
        if (claims == null) {
            return null;
        }
        try {
            TokenClaims identity = identity(claims);
            if (identity == null) {
                return null;
            }
            String challenge = claims.get("challenge", String.class);
            String operation = claims.get("operation", String.class);
            if (challenge == null
                    || challenge.isBlank()
                    || operation == null
                    || operation.isBlank()) {
                return null;
            }
            return new PasskeyChallengeClaims(
                    identity.userId(), identity.tokenVersion(), challenge, operation);
        } catch (Exception e) {
            return null;
        }
    }

    private String generate(Integer userId, int tokenVersion, String purpose, long ttlMillis) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("ver", tokenVersion)
                .claim("purpose", purpose)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMillis))
                .signWith(key)
                .compact();
    }

    private TokenClaims parsePurpose(String token, String requiredPurpose) {
        Claims claims = parseClaims(token, requiredPurpose);
        if (claims == null) {
            return null;
        }
        try {
            return identity(claims);
        } catch (Exception e) {
            return null;
        }
    }

    private Claims parseClaims(String token, String requiredPurpose) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            Claims claims =
                    Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            String purpose = claims.get("purpose", String.class);
            if (!requiredPurpose.equals(purpose)) {
                return null;
            }
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private TokenClaims identity(Claims claims) {
        Integer userId = Integer.valueOf(claims.getSubject());
        Object version = claims.get("ver");
        if (!(version instanceof Number number) || number.intValue() < 0) {
            return null;
        }
        return new TokenClaims(userId, number.intValue());
    }

    /** JWT 中与身份校验相关的声明。 */
    public record TokenClaims(Integer userId, int tokenVersion) {}

    /** step-up JWT 中与身份及认证方式相关的声明。 */
    public record StepUpClaims(Integer userId, int tokenVersion, String method) {}

    /** Passkey challenge token 中与验证相关的声明。 */
    public record PasskeyChallengeClaims(
            Integer userId, int tokenVersion, String challenge, String operation) {}

    private static SecretKey resolveKey(String secret) {
        if (secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES) {
            return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
        log.warn(
                "jwt.secret is missing or shorter than {} bytes; generating an in-memory random"
                        + " key. All tokens will invalidate on restart. Configure JWT_SECRET for"
                        + " production.",
                MIN_SECRET_BYTES);
        byte[] randomBytes = new byte[MIN_SECRET_BYTES];
        new SecureRandom().nextBytes(randomBytes);
        return Keys.hmacShaKeyFor(randomBytes);
    }
}
