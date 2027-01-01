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
import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticationRequest;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.RegistrationRequest;
import com.webauthn4j.data.attestation.authenticator.AAGUID;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.COSEKey;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.SysUserPasskeyMapper;
import io.github.malonetalk.model.bo.PasskeyCredentialBo;
import io.github.malonetalk.model.bo.PasskeyOptionsBo;
import io.github.malonetalk.model.bo.PasskeyRegistrationResultBo;
import io.github.malonetalk.model.dto.PasskeyAssertionDto;
import io.github.malonetalk.model.dto.PasskeyCredentialDto;
import io.github.malonetalk.model.dto.PasskeyRegisterVerifyDto;
import io.github.malonetalk.model.po.SysUserPasskeyPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.properties.SecondFactorProperties;
import io.github.malonetalk.service.permission.PasskeyService;
import io.github.malonetalk.service.permission.RecoveryCodeService;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.utils.JwtUtils;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasskeyServiceImpl implements PasskeyService {

    private static final String OPERATION_REGISTER = "register";
    private static final String OPERATION_AUTHENTICATE = "authenticate";
    private static final long TIMEOUT_MILLIS = 60_000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SysUserMapper sysUserMapper;
    private final SysUserPasskeyMapper passkeyMapper;
    private final SecondFactorStateSupport support;
    private final RecoveryCodeService recoveryCodes;
    private final SecondFactorService secondFactorService;
    private final JwtUtils jwtUtils;
    private final SecondFactorProperties properties;
    private final ObjectConverter objectConverter = new ObjectConverter();
    private final WebAuthnManager webAuthnManager =
            WebAuthnManager.createNonStrictWebAuthnManager(objectConverter);

    @Override
    public PasskeyOptionsBo registrationOptions(Integer userId) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        List<SysUserPasskeyPo> existing = passkeyRows(userId);
        if (existing.size() >= properties.getPasskey().getMaxCredentialsPerUser()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CREDENTIAL_LIMIT_EXCEEDED)
                    .toException();
        }
        byte[] challengeBytes = randomBytes(32);
        String challengeBase64Url = base64Url(challengeBytes);
        String challengeToken =
                jwtUtils.generatePasskeyChallenge(
                        userId, tokenVersion(user), challengeBase64Url, OPERATION_REGISTER);
        return new PasskeyOptionsBo(
                challengeToken, creationOptions(user, challengeBase64Url, existing));
    }

    @Transactional
    @Override
    public PasskeyRegistrationResultBo verifyRegistration(
            Integer userId, PasskeyRegisterVerifyDto request) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        JwtUtils.PasskeyChallengeClaims challenge =
                requireChallenge(user, request.challengeToken(), OPERATION_REGISTER);
        PasskeyCredentialDto dto = request.credential();
        RegistrationRequest registrationRequest =
                new RegistrationRequest(
                        decodeBase64Url(dto.attestationObject()),
                        decodeBase64Url(dto.clientDataJSON()),
                        null,
                        transportValues(dto.transports()));
        RegistrationData registrationData;
        try {
            registrationData =
                    webAuthnManager.verify(
                            registrationRequest,
                            registrationParameters(user, challenge.challenge()));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        var authData = registrationData.getAttestationObject().getAuthenticatorData();
        if (!authData.isFlagUP() || !authData.isFlagUV()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        AttestedCredentialData attested = authData.getAttestedCredentialData();
        if (attested == null
                || attested.getCredentialId() == null
                || attested.getCOSEKey() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        byte[] credentialId = attested.getCredentialId();
        if (passkeyMapper.selectCount(
                                Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                        .eq(SysUserPasskeyPo::getUserId, userId)
                                        .apply("credential_id = {0}", (Object) credentialId))
                        > 0
                || findByCredentialId(credentialId) != null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        long priorPasskeys = existingCount(userId);
        SysUserPasskeyPo row = new SysUserPasskeyPo();
        row.setUserId(userId);
        row.setCredentialId(credentialId);
        try {
            row.setPublicKey(
                    objectConverter.getCborConverter().writeValueAsBytes(attested.getCOSEKey()));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        row.setSignCount(authData.getSignCount());
        row.setName(request.name().trim());
        row.setTransports(joinTransportValues(registrationData.getTransports()));
        row.setAaguid(attested.getAaguid().getValue().toString());
        row.setBackupEligible(authData.isFlagBE());
        row.setBackupState(authData.isFlagBS());
        try {
            passkeyMapper.insert(row);
        } catch (RuntimeException e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        List<String> generatedRecoveryCodes = List.of();
        boolean hasTotp = Boolean.TRUE.equals(user.getTotpEnabled());
        if (!hasTotp && priorPasskeys == 0) {
            generatedRecoveryCodes = recoveryCodes.regenerate(userId).codes();
        }
        return new PasskeyRegistrationResultBo(
                PasskeyCredentialBo.builder()
                        .id(row.getId())
                        .name(row.getName())
                        .createTime(LocalDateTime.now())
                        .build(),
                generatedRecoveryCodes);
    }

    @Override
    public PasskeyOptionsBo authenticationOptions(Integer userId) {
        requireAvailable();
        support.requireActiveState(userId);
        List<SysUserPasskeyPo> rows = passkeyRows(userId);
        if (rows.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .toException();
        }
        byte[] challengeBytes = randomBytes(32);
        String challengeBase64Url = base64Url(challengeBytes);
        String challengeToken =
                jwtUtils.generatePasskeyChallenge(
                        userId,
                        tokenVersion(support.requireActiveState(userId)),
                        challengeBase64Url,
                        OPERATION_AUTHENTICATE);
        return new PasskeyOptionsBo(challengeToken, requestOptions(challengeBase64Url, rows));
    }

    @Transactional
    @Override
    public void verifyAssertion(Integer userId, PasskeyAssertionDto request) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        JwtUtils.PasskeyChallengeClaims challenge =
                requireChallenge(user, request.challengeToken(), OPERATION_AUTHENTICATE);
        PasskeyCredentialDto dto = request.credential();
        byte[] credentialId = decodeBase64Url(dto.id());
        SysUserPasskeyPo row = findByCredentialId(credentialId);
        if (row == null || !userId.equals(row.getUserId())) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        AuthenticationRequest authenticationRequest =
                new AuthenticationRequest(
                        credentialId,
                        dto.userHandle() == null ? null : decodeBase64Url(dto.userHandle()),
                        decodeBase64Url(dto.authenticatorData()),
                        decodeBase64Url(dto.clientDataJSON()),
                        null,
                        decodeBase64Url(dto.signature()));
        AuthenticationData authenticationData;
        try {
            authenticationData =
                    webAuthnManager.verify(
                            authenticationRequest,
                            new AuthenticationParameters(
                                    serverProperty(challenge.challenge()),
                                    credentialRecord(row),
                                    List.of(row.getCredentialId()),
                                    true,
                                    true));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        var authData = authenticationData.getAuthenticatorData();
        if (!authData.isFlagUP() || !authData.isFlagUV()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        if (!Arrays.equals(credentialId, authenticationData.getCredentialId())) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        byte[] returnedUserHandle = authenticationData.getUserHandle();
        if (returnedUserHandle != null
                && returnedUserHandle.length > 0
                && !Arrays.equals(returnedUserHandle, userHandleBytes(userId))) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        SysUserPasskeyPo patch = new SysUserPasskeyPo();
        patch.setId(row.getId());
        patch.setSignCount(authData.getSignCount());
        patch.setLastUsedAt(LocalDateTime.now());
        passkeyMapper.updateById(patch);
    }

    @Override
    public List<PasskeyCredentialBo> list(Integer userId) {
        return passkeyRows(userId).stream()
                .map(
                        row ->
                                PasskeyCredentialBo.builder()
                                        .id(row.getId())
                                        .name(row.getName())
                                        .createTime(row.getCreateTime())
                                        .lastUsedAt(row.getLastUsedAt())
                                        .build())
                .toList();
    }

    @Transactional
    @Override
    public void remove(Integer userId, Long id, boolean allowLastFactorRemoval) {
        SysUserPasskeyPo row =
                id == null
                        ? null
                        : passkeyMapper.selectOne(
                                Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                        .eq(SysUserPasskeyPo::getId, id)
                                        .eq(SysUserPasskeyPo::getUserId, userId));
        if (row == null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CREDENTIAL_NOT_FOUND)
                    .toException();
        }
        SysUserPo state = support.requireActiveState(userId);
        boolean hasTotp = Boolean.TRUE.equals(state.getTotpEnabled());
        boolean passkeyUsable = properties.getPasskey().isEnabled();
        long remaining = existingCount(userId) - 1;
        if (passkeyUsable
                && !hasTotp
                && remaining <= 0
                && secondFactorService.status(userId).effectiveRequired()
                && !allowLastFactorRemoval) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_LAST_FACTOR_REQUIRED)
                    .toException();
        }
        passkeyMapper.deleteById(id);
        if (!hasTotp && (!passkeyUsable || remaining <= 0)) {
            recoveryCodes.clear(userId);
        }
    }

    private void requireAvailable() {
        secondFactorService.requireEnabled();
        if (!properties.getPasskey().isEnabled()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_DISABLED).toException();
        }
        if (properties.getPasskey().getRpId() == null
                || properties.getPasskey().getRpId().isBlank()
                || properties.getPasskey().getAllowedOrigins().stream()
                        .noneMatch(origin -> origin != null && !origin.isBlank())) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CONFIG_INVALID).toException();
        }
    }

    private RegistrationParameters registrationParameters(SysUserPo user, String challenge) {
        List<PublicKeyCredentialParameters> params =
                List.of(
                        new PublicKeyCredentialParameters(
                                PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256),
                        new PublicKeyCredentialParameters(
                                PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.RS256));
        return new RegistrationParameters(serverPropertyFor(user, challenge), params, true, true);
    }

    private ServerProperty serverProperty(String challenge) {
        Set<Origin> origins =
                properties.getPasskey().getAllowedOrigins().stream()
                        .filter(origin -> origin != null && !origin.isBlank())
                        .map(Origin::new)
                        .collect(Collectors.toSet());
        return ServerProperty.builder()
                .origins(origins)
                .rpId(properties.getPasskey().getRpId())
                .challenge(new DefaultChallenge(decodeBase64Url(challenge)))
                .build();
    }

    private ServerProperty serverPropertyFor(SysUserPo user, String challenge) {
        return serverProperty(challenge);
    }

    private JwtUtils.PasskeyChallengeClaims requireChallenge(
            SysUserPo user, String challengeToken, String expectedOperation) {
        JwtUtils.PasskeyChallengeClaims claims = jwtUtils.parsePasskeyChallenge(challengeToken);
        if (claims == null
                || !user.getId().equals(claims.userId())
                || claims.tokenVersion() != tokenVersion(user)
                || !expectedOperation.equals(claims.operation())) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CHALLENGE_INVALID).toException();
        }
        return claims;
    }

    private CredentialRecordImpl credentialRecord(SysUserPasskeyPo row) {
        try {
            COSEKey coseKey =
                    objectConverter.getCborConverter().readValue(row.getPublicKey(), COSEKey.class);
            AttestedCredentialData attested =
                    new AttestedCredentialData(
                            parseAaguid(row.getAaguid()), row.getCredentialId(), coseKey);
            return new CredentialRecordImpl(
                    new NoneAttestationStatement(),
                    true,
                    Boolean.TRUE.equals(row.getBackupEligible()),
                    Boolean.TRUE.equals(row.getBackupState()),
                    row.getSignCount() == null ? 0L : row.getSignCount(),
                    attested,
                    null,
                    null,
                    null,
                    parseTransports(row.getTransports()));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
    }

    private Map<String, Object> creationOptions(
            SysUserPo user, String challenge, List<SysUserPasskeyPo> existing) {
        Map<String, Object> rp = new LinkedHashMap<>();
        rp.put("id", properties.getPasskey().getRpId());
        rp.put("name", properties.getPasskey().getRpName());
        Map<String, Object> userEntity = new LinkedHashMap<>();
        userEntity.put("id", base64Url(userHandleBytes(user.getId())));
        userEntity.put("name", user.getUsername());
        userEntity.put(
                "displayName",
                user.getDisplayName() == null || user.getDisplayName().isBlank()
                        ? user.getUsername()
                        : user.getDisplayName());
        Map<String, Object> selection = new LinkedHashMap<>();
        selection.put("residentKey", "preferred");
        selection.put("userVerification", "required");
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("rp", rp);
        options.put("user", userEntity);
        options.put("challenge", challenge);
        options.put("pubKeyCredParams", pubKeyCredParams());
        options.put("timeout", TIMEOUT_MILLIS);
        options.put("attestation", "none");
        options.put("authenticatorSelection", selection);
        options.put("excludeCredentials", descriptors(existing));
        options.put("extensions", Map.of());
        return options;
    }

    private Map<String, Object> requestOptions(String challenge, List<SysUserPasskeyPo> rows) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("challenge", challenge);
        options.put("rpId", properties.getPasskey().getRpId());
        options.put("timeout", TIMEOUT_MILLIS);
        options.put("allowCredentials", descriptors(rows));
        options.put("userVerification", "required");
        options.put("extensions", Map.of());
        return options;
    }

    private List<Map<String, Object>> pubKeyCredParams() {
        List<Map<String, Object>> params = new ArrayList<>();
        params.add(Map.of("type", "public-key", "alg", -7));
        params.add(Map.of("type", "public-key", "alg", -257));
        return params;
    }

    private List<Map<String, Object>> descriptors(List<SysUserPasskeyPo> rows) {
        return rows.stream()
                .map(
                        row -> {
                            Map<String, Object> descriptor = new LinkedHashMap<>();
                            descriptor.put("type", "public-key");
                            descriptor.put("id", base64Url(row.getCredentialId()));
                            Set<String> transports = transportStrings(row.getTransports());
                            if (!transports.isEmpty()) {
                                descriptor.put("transports", transports);
                            }
                            return descriptor;
                        })
                .toList();
    }

    private List<SysUserPasskeyPo> passkeyRows(Integer userId) {
        return passkeyMapper.selectList(
                Wrappers.<SysUserPasskeyPo>lambdaQuery()
                        .eq(SysUserPasskeyPo::getUserId, userId)
                        .orderByAsc(SysUserPasskeyPo::getCreateTime));
    }

    private long existingCount(Integer userId) {
        return passkeyMapper.selectCount(
                Wrappers.<SysUserPasskeyPo>lambdaQuery().eq(SysUserPasskeyPo::getUserId, userId));
    }

    private SysUserPasskeyPo findByCredentialId(byte[] credentialId) {
        return passkeyMapper.selectOne(
                Wrappers.<SysUserPasskeyPo>lambdaQuery()
                        .apply("credential_id = {0}", (Object) credentialId)
                        .last("LIMIT 1"));
    }

    private static int tokenVersion(SysUserPo user) {
        return user.getTokenVersion() == null ? 0 : user.getTokenVersion();
    }

    private static byte[] userHandleBytes(Integer userId) {
        return String.valueOf(userId).getBytes(StandardCharsets.UTF_8);
    }

    private static AAGUID parseAaguid(String value) {
        if (value == null || value.isBlank()) {
            return AAGUID.ZERO;
        }
        try {
            if (value.contains("-")) {
                return new AAGUID(UUID.fromString(value));
            }
            byte[] bytes = hexToBytes(value);
            return new AAGUID(bytes);
        } catch (RuntimeException e) {
            return AAGUID.ZERO;
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] decodeBase64Url(String value) {
        if (value == null || value.isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        try {
            String normalized = value.replace('-', '+').replace('_', '/');
            int padding = (4 - normalized.length() % 4) % 4;
            return Base64.getDecoder().decode(normalized + "=".repeat(padding));
        } catch (IllegalArgumentException e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
    }

    private static byte[] hexToBytes(String value) {
        if (value.length() % 2 != 0) {
            throw new IllegalArgumentException("Invalid AAGUID hex.");
        }
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private static Set<String> transportValues(List<String> transports) {
        if (transports == null) {
            return Set.of();
        }
        return transports.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String joinTransportValues(
            Set<com.webauthn4j.data.AuthenticatorTransport> transports) {
        if (transports == null || transports.isEmpty()) {
            return null;
        }
        return transports.stream()
                .map(com.webauthn4j.data.AuthenticatorTransport::getValue)
                .sorted()
                .collect(Collectors.joining(","));
    }

    private static Set<com.webauthn4j.data.AuthenticatorTransport> parseTransports(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        Set<com.webauthn4j.data.AuthenticatorTransport> result = new LinkedHashSet<>();
        for (String item : value.split(",")) {
            if (!item.isBlank()) {
                try {
                    result.add(com.webauthn4j.data.AuthenticatorTransport.create(item.trim()));
                } catch (RuntimeException ignored) {
                    // 无法识别的历史传输方式不影响断言验证的其他校验。
                }
            }
        }
        return result;
    }

    private static Set<String> transportStrings(String value) {
        return parseTransports(value).stream()
                .map(com.webauthn4j.data.AuthenticatorTransport::getValue)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
