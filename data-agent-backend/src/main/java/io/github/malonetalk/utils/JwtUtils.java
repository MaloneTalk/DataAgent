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
 * 使用 HMAC 密钥签发和校验 JWT，承载 userId 与会话版本；权限由请求处理流程实时查询，不写入 token。
 *
 * <p>密钥来源环境变量 {@code JWT_SECRET}（须 ≥ 32 字节）；未配置或过短时启动期生成随机密钥并告警——
 * 此时重启会让所有已签发 token 失效，生产环境必须配置固定密钥。
 * 不维护刷新 token 或黑名单；改密或重置密码时递增用户 tokenVersion 使旧 token 失效，客户端登出时清除本地 token。
 */
@Component
@Slf4j
public class JwtUtils {

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long expirationMillis;

    /** 按小时配置有效期；密钥为 null 或不足 32 个 UTF-8 字节时生成仅本次运行有效的随机密钥。 */
    public JwtUtils(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration-hours:24}") long expirationHours) {
        this.key = resolveKey(secret);
        this.expirationMillis = expirationHours * 3600_000L;
    }

    /**
     * 将用户 ID 写入 subject、会话版本写入 ver claim，按配置有效期签发 token。
     * 调用方须提供有效 ID；null 会写入字符串 "null"，无法被 {@link #parse(String)} 解析为身份。
     */
    public String generate(Integer userId, int tokenVersion) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("ver", tokenVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMillis))
                .signWith(key)
                .compact();
    }

    /**
     * 验证签名和有效期并解析用户 ID 与会话版本；空 token、签名错误、过期、非整数 subject 或缺失 ver 均返回 null。
     * 输入不做首尾空白裁剪，由调用方负责从请求头提取 token。缺少 ver 的旧 token 不再被接受。
     */
    public TokenClaims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            var claims =
                    Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Integer userId = Integer.valueOf(claims.getSubject());
            Object version = claims.get("ver");
            if (!(version instanceof Number number) || number.intValue() < 0) {
                return null;
            }
            return new TokenClaims(userId, number.intValue());
        } catch (Exception e) {
            return null;
        }
    }

    /** JWT 中与身份校验相关的声明。 */
    public record TokenClaims(Integer userId, int tokenVersion) {}

    private static SecretKey resolveKey(String secret) {
        if (secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES) {
            return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
        log.warn(
                "jwt.secret is missing or shorter than {} bytes; generating an in-memory random"
                        + " key. All tokens will invalidate on restart. Configure JWT_SECRET for"
                        + " production.",
                MIN_SECRET_BYTES);
        // 随机密钥只保存在当前实例中，应用重启后无法验证之前签发的 token。
        byte[] randomBytes = new byte[MIN_SECRET_BYTES];
        new SecureRandom().nextBytes(randomBytes);
        return Keys.hmacShaKeyFor(randomBytes);
    }
}
