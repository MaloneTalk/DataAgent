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
package io.github.malonetalk.service.permission.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SecondFactorVerificationMapper;
import io.github.malonetalk.model.bo.SecondFactorApprovalBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationStatusBo;
import io.github.malonetalk.model.po.SecondFactorVerificationPo;
import io.github.malonetalk.properties.SecondFactorProperties;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.service.permission.SecondFactorVerificationService;
import io.github.malonetalk.utils.RandomCodeUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SecondFactorVerificationServiceImpl implements SecondFactorVerificationService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_CONSUMED = "CONSUMED";
    private static final String STATUS_EXPIRED = "EXPIRED";

    private final SecondFactorVerificationMapper mapper;
    private final SecondFactorService secondFactorService;
    private final SecondFactorProperties properties;
    private final ThirdPartyAuthProperties thirdPartyAuthProperties;

    @Transactional
    @Override
    public SecondFactorVerificationBo create(Integer userId, Long patId, String toolName) {
        secondFactorService.requireEnabled();
        String verificationId = RandomCodeUtils.alphanumeric(32);
        String pollSecret = RandomCodeUtils.alphanumeric(48);
        String userCode = RandomCodeUtils.alphanumeric(8).toUpperCase(Locale.ROOT);
        LocalDateTime expiresAt = LocalDateTime.now().plus(properties.getVerificationSessionTtl());
        SecondFactorVerificationPo row = new SecondFactorVerificationPo();
        row.setVerificationId(verificationId);
        row.setUserId(userId);
        row.setPatId(patId);
        row.setPollSecretHash(hash(pollSecret));
        row.setUserCode(userCode);
        row.setStatus(STATUS_PENDING);
        row.setExpiresAt(expiresAt);
        mapper.insert(row);
        String baseUrl = resolvePublicBaseUrl();
        String url =
                (baseUrl == null || baseUrl.isBlank() ? "" : baseUrl.replaceAll("/+$", ""))
                        + "/second-factor/verify?session="
                        + encode(verificationId)
                        + "&code="
                        + encode(userCode);
        return new SecondFactorVerificationBo(verificationId, url, userCode, pollSecret, expiresAt);
    }

    @Transactional
    @Override
    public SecondFactorVerificationStatusBo poll(
            Integer userId, Long patId, String verificationId, String pollSecret) {
        SecondFactorVerificationPo row = find(verificationId);
        if (row == null
                || !userId.equals(row.getUserId())
                || (patId != null && !patId.equals(row.getPatId()))
                || !matches(pollSecret, row.getPollSecretHash())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_VERIFICATION_SESSION_INVALID)
                    .toException();
        }
        LocalDateTime now = LocalDateTime.now();
        if (STATUS_PENDING.equals(row.getStatus()) && !row.getExpiresAt().isAfter(now)) {
            markExpired(row);
            return new SecondFactorVerificationStatusBo(STATUS_EXPIRED, null);
        }
        if (!STATUS_APPROVED.equals(row.getStatus())) {
            return new SecondFactorVerificationStatusBo(row.getStatus(), null);
        }
        int consumed =
                mapper.update(
                        new SecondFactorVerificationPo(),
                        Wrappers.<SecondFactorVerificationPo>lambdaUpdate()
                                .eq(SecondFactorVerificationPo::getId, row.getId())
                                .eq(SecondFactorVerificationPo::getStatus, STATUS_APPROVED)
                                .set(SecondFactorVerificationPo::getStatus, STATUS_CONSUMED)
                                .set(SecondFactorVerificationPo::getConsumedAt, now));
        if (consumed == 0) {
            return new SecondFactorVerificationStatusBo(STATUS_CONSUMED, null);
        }
        return new SecondFactorVerificationStatusBo(
                STATUS_CONSUMED,
                secondFactorService.issueStepUp(
                        userId, SecondFactorService.METHOD_CLI_VERIFICATION));
    }

    @Override
    public SecondFactorApprovalBo describe(Integer userId, String verificationId) {
        SecondFactorVerificationPo row = find(verificationId);
        if (row == null || !userId.equals(row.getUserId())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_VERIFICATION_SESSION_INVALID)
                    .toException();
        }
        expireIfNeeded(row);
        return new SecondFactorApprovalBo(
                row.getVerificationId(), row.getUserCode(), row.getStatus(), row.getExpiresAt());
    }

    @Transactional
    @Override
    public void approve(Integer userId, String verificationId) {
        secondFactorService.requireEnabled();
        SecondFactorVerificationPo row = find(verificationId);
        if (row == null || !userId.equals(row.getUserId())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_VERIFICATION_SESSION_INVALID)
                    .toException();
        }
        expireIfNeeded(row);
        if (!STATUS_PENDING.equals(row.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_VERIFICATION_SESSION_INVALID)
                    .toException();
        }
        LocalDateTime now = LocalDateTime.now();
        int updated =
                mapper.update(
                        new SecondFactorVerificationPo(),
                        Wrappers.<SecondFactorVerificationPo>lambdaUpdate()
                                .eq(SecondFactorVerificationPo::getId, row.getId())
                                .eq(SecondFactorVerificationPo::getStatus, STATUS_PENDING)
                                .set(SecondFactorVerificationPo::getStatus, STATUS_APPROVED)
                                .set(SecondFactorVerificationPo::getApprovedAt, now));
        if (updated == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_VERIFICATION_SESSION_INVALID)
                    .toException();
        }
    }

    private SecondFactorVerificationPo find(String verificationId) {
        if (verificationId == null || verificationId.isBlank()) {
            return null;
        }
        return mapper.selectOne(
                Wrappers.<SecondFactorVerificationPo>lambdaQuery()
                        .eq(SecondFactorVerificationPo::getVerificationId, verificationId));
    }

    private void expireIfNeeded(SecondFactorVerificationPo row) {
        if (STATUS_PENDING.equals(row.getStatus())
                && !row.getExpiresAt().isAfter(LocalDateTime.now())) {
            markExpired(row);
        }
    }

    private void markExpired(SecondFactorVerificationPo row) {
        mapper.update(
                new SecondFactorVerificationPo(),
                Wrappers.<SecondFactorVerificationPo>lambdaUpdate()
                        .eq(SecondFactorVerificationPo::getId, row.getId())
                        .eq(SecondFactorVerificationPo::getStatus, STATUS_PENDING)
                        .set(SecondFactorVerificationPo::getStatus, STATUS_EXPIRED));
        row.setStatus(STATUS_EXPIRED);
    }

    private String resolvePublicBaseUrl() {
        if (properties.getPublicBaseUrl() != null && !properties.getPublicBaseUrl().isBlank()) {
            return properties.getPublicBaseUrl();
        }
        return thirdPartyAuthProperties.getPublicBaseUrl();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String hash(String value) {
        return Sha256Utils.sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean matches(String raw, String expectedHash) {
        if (raw == null || expectedHash == null) {
            return false;
        }
        String actual = hash(raw);
        return MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.UTF_8),
                expectedHash.getBytes(StandardCharsets.UTF_8));
    }
}
