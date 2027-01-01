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
import io.github.malonetalk.mapper.SysUserRecoveryCodeMapper;
import io.github.malonetalk.model.bo.RecoveryCodesBo;
import io.github.malonetalk.model.po.SysUserRecoveryCodePo;
import io.github.malonetalk.service.permission.RecoveryCodeService;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.utils.RandomCodeUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RecoveryCodeServiceImpl implements RecoveryCodeService {

    private static final int CODE_COUNT = 10;
    private static final int CODE_LENGTH = 12;

    private final SysUserRecoveryCodeMapper recoveryCodeMapper;
    private final SecondFactorService secondFactorService;

    @Transactional
    @Override
    public RecoveryCodesBo regenerate(Integer userId) {
        secondFactorService.requireEnabled();
        if (!secondFactorService.hasBoundFactor(userId)) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .message("Bind TOTP or Passkey before generating recovery codes.")
                    .toException();
        }
        recoveryCodeMapper.delete(
                Wrappers.<SysUserRecoveryCodePo>lambdaQuery()
                        .eq(SysUserRecoveryCodePo::getUserId, userId));
        List<String> codes =
                java.util.stream.IntStream.range(0, CODE_COUNT)
                        .mapToObj(ignored -> generateCode())
                        .toList();
        List<SysUserRecoveryCodePo> rows =
                codes.stream()
                        .map(
                                code -> {
                                    SysUserRecoveryCodePo row = new SysUserRecoveryCodePo();
                                    row.setUserId(userId);
                                    row.setCodeHash(hash(code));
                                    return row;
                                })
                        .toList();
        recoveryCodeMapper.insert(rows);
        return new RecoveryCodesBo(codes);
    }

    @Transactional
    @Override
    public void verifyAndConsume(Integer userId, String code) {
        secondFactorService.requireEnabled();
        if (!secondFactorService.hasBoundFactor(userId)) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .message("Bind TOTP or Passkey before using recovery codes.")
                    .toException();
        }
        List<SysUserRecoveryCodePo> rows =
                recoveryCodeMapper.selectList(
                        Wrappers.<SysUserRecoveryCodePo>lambdaQuery()
                                .eq(SysUserRecoveryCodePo::getUserId, userId)
                                .isNull(SysUserRecoveryCodePo::getUsedAt));
        if (rows.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.RECOVERY_CODES_NOT_GENERATED)
                    .toException();
        }
        String normalized = normalize(code);
        if (normalized.isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.RECOVERY_CODE_INVALID).toException();
        }
        String presentedHash = hash(normalized);
        for (SysUserRecoveryCodePo row : rows) {
            if (MessageDigest.isEqual(
                    presentedHash.getBytes(StandardCharsets.UTF_8),
                    row.getCodeHash().getBytes(StandardCharsets.UTF_8))) {
                SysUserRecoveryCodePo patch = new SysUserRecoveryCodePo();
                patch.setUsedAt(LocalDateTime.now());
                int updated =
                        recoveryCodeMapper.update(
                                patch,
                                Wrappers.<SysUserRecoveryCodePo>lambdaUpdate()
                                        .eq(SysUserRecoveryCodePo::getId, row.getId())
                                        .isNull(SysUserRecoveryCodePo::getUsedAt));
                if (updated == 0) {
                    throw BusinessErrorBuilder.forType(ErrorType.RECOVERY_CODE_INVALID)
                            .toException();
                }
                return;
            }
        }
        throw BusinessErrorBuilder.forType(ErrorType.RECOVERY_CODE_INVALID).toException();
    }

    @Transactional
    @Override
    public void clear(Integer userId) {
        recoveryCodeMapper.delete(
                Wrappers.<SysUserRecoveryCodePo>lambdaQuery()
                        .eq(SysUserRecoveryCodePo::getUserId, userId));
    }

    private static String generateCode() {
        return RandomCodeUtils.alphanumeric(CODE_LENGTH).toUpperCase(Locale.ROOT);
    }

    private static String normalize(String code) {
        return code == null
                ? ""
                : code.trim().replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
    }

    private static String hash(String code) {
        return Sha256Utils.sha256Hex(code.getBytes(StandardCharsets.UTF_8));
    }
}
