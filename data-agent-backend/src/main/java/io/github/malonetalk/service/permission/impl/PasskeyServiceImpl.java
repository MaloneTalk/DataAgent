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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yubico.webauthn.AssertionRequest;
import com.yubico.webauthn.AssertionResult;
import com.yubico.webauthn.CredentialRepository;
import com.yubico.webauthn.FinishAssertionOptions;
import com.yubico.webauthn.FinishRegistrationOptions;
import com.yubico.webauthn.RegisteredCredential;
import com.yubico.webauthn.RegistrationResult;
import com.yubico.webauthn.RelyingParty;
import com.yubico.webauthn.StartRegistrationOptions;
import com.yubico.webauthn.data.AttestationConveyancePreference;
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria;
import com.yubico.webauthn.data.AuthenticatorTransport;
import com.yubico.webauthn.data.ByteArray;
import com.yubico.webauthn.data.PublicKeyCredential;
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions;
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor;
import com.yubico.webauthn.data.PublicKeyCredentialParameters;
import com.yubico.webauthn.data.PublicKeyCredentialRequestOptions;
import com.yubico.webauthn.data.PublicKeyCredentialType;
import com.yubico.webauthn.data.RelyingPartyIdentity;
import com.yubico.webauthn.data.ResidentKeyRequirement;
import com.yubico.webauthn.data.UserIdentity;
import com.yubico.webauthn.data.UserVerificationRequirement;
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
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasskeyServiceImpl implements PasskeyService {

    private static final String OPERATION_REGISTER = "register";
    private static final String OPERATION_AUTHENTICATE = "authenticate";

    private final SysUserMapper sysUserMapper;
    private final SysUserPasskeyMapper passkeyMapper;
    private final SecondFactorStateSupport support;
    private final RecoveryCodeService recoveryCodes;
    private final SecondFactorService secondFactorService;
    private final JwtUtils jwtUtils;
    private final SecondFactorProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public PasskeyOptionsBo registrationOptions(Integer userId) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        List<SysUserPasskeyPo> existing = passkeyRows(userId);
        if (existing.size() >= properties.getPasskey().getMaxCredentialsPerUser()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CREDENTIAL_LIMIT_EXCEEDED)
                    .toException();
        }
        RelyingParty party = relyingParty();
        UserIdentity identity = userIdentity(user);
        PublicKeyCredentialCreationOptions options =
                party.startRegistration(
                        StartRegistrationOptions.builder()
                                .user(identity)
                                .authenticatorSelection(
                                        AuthenticatorSelectionCriteria.builder()
                                                .residentKey(ResidentKeyRequirement.PREFERRED)
                                                .userVerification(
                                                        UserVerificationRequirement.REQUIRED)
                                                .build())
                                .build());
        int tokenVersion = tokenVersion(user);
        String challengeToken =
                jwtUtils.generatePasskeyChallenge(
                        userId,
                        tokenVersion,
                        options.getChallenge().getBase64Url(),
                        OPERATION_REGISTER);
        try {
            return new PasskeyOptionsBo(
                    challengeToken, publicKeyMap(options.toCredentialsCreateJson()));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CONFIG_INVALID)
                    .cause(e)
                    .toException();
        }
    }

    @Transactional
    @Override
    public PasskeyRegistrationResultBo verifyRegistration(
            Integer userId, PasskeyRegisterVerifyDto request) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        JwtUtils.PasskeyChallengeClaims challenge =
                requireChallenge(user, request.challengeToken(), OPERATION_REGISTER);
        PublicKeyCredentialCreationOptions options =
                registrationRequestOptions(user, challenge.challenge());
        PublicKeyCredential<?, ?> credential = parseRegistrationCredential(request.credential());
        if (credential == null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        RegistrationResult result;
        try {
            @SuppressWarnings("unchecked")
            var registrationCredential =
                    (PublicKeyCredential<
                                    com.yubico.webauthn.data.AuthenticatorAttestationResponse,
                                    com.yubico.webauthn.data.ClientRegistrationExtensionOutputs>)
                            credential;
            result =
                    relyingParty()
                            .finishRegistration(
                                    FinishRegistrationOptions.builder()
                                            .request(options)
                                            .response(registrationCredential)
                                            .build());
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        if (!result.isUserVerified()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        long priorPasskeys = existingCount(userId);
        String credentialIdBase64 = result.getKeyId().getId().getBase64Url();
        if (passkeyMapper.selectCount(
                        Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                .eq(SysUserPasskeyPo::getUserId, userId)
                                .apply("credential_id = {0}", result.getKeyId().getId().getBytes()))
                > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        SysUserPasskeyPo row = new SysUserPasskeyPo();
        row.setUserId(userId);
        row.setCredentialId(result.getKeyId().getId().getBytes());
        row.setPublicKey(result.getPublicKeyCose().getBytes());
        row.setSignCount(result.getSignatureCount());
        row.setName(request.name().trim());
        row.setTransports(
                joinTransports(
                        new java.util.LinkedHashSet<>(
                                result.getKeyId()
                                        .getTransports()
                                        .orElse(java.util.Collections.emptySortedSet()))));
        row.setAaguid(result.getAaguid().getHex());
        row.setBackupEligible(result.isBackupEligible());
        row.setBackupState(result.isBackedUp());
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
        SysUserPo user = support.requireActiveState(userId);
        List<SysUserPasskeyPo> rows = passkeyRows(userId);
        if (rows.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .toException();
        }
        PublicKeyCredentialRequestOptions options =
                PublicKeyCredentialRequestOptions.builder()
                        .challenge(randomByteArray())
                        .rpId(properties.getPasskey().getRpId())
                        .allowCredentials(descriptors(rows))
                        .userVerification(UserVerificationRequirement.REQUIRED)
                        .build();
        AssertionRequest request =
                AssertionRequest.builder()
                        .publicKeyCredentialRequestOptions(options)
                        .username(user.getUsername())
                        .build();
        String challengeToken =
                jwtUtils.generatePasskeyChallenge(
                        userId,
                        tokenVersion(user),
                        options.getChallenge().getBase64Url(),
                        OPERATION_AUTHENTICATE);
        try {
            return new PasskeyOptionsBo(
                    challengeToken, publicKeyMap(request.toCredentialsGetJson()));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CONFIG_INVALID)
                    .cause(e)
                    .toException();
        }
    }

    @Transactional
    @Override
    public void verifyAssertion(Integer userId, PasskeyAssertionDto request) {
        requireAvailable();
        SysUserPo user = support.requireActiveState(userId);
        JwtUtils.PasskeyChallengeClaims challenge =
                requireChallenge(user, request.challengeToken(), OPERATION_AUTHENTICATE);
        AssertionRequest assertionRequest = assertionRequest(user, challenge.challenge());
        PublicKeyCredential<?, ?> credential = parseAssertionCredential(request.credential());
        if (credential == null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        AssertionResult result;
        try {
            @SuppressWarnings("unchecked")
            var assertionCredential =
                    (PublicKeyCredential<
                                    com.yubico.webauthn.data.AuthenticatorAssertionResponse,
                                    com.yubico.webauthn.data.ClientAssertionExtensionOutputs>)
                            credential;
            result =
                    relyingParty()
                            .finishAssertion(
                                    FinishAssertionOptions.builder()
                                            .request(assertionRequest)
                                            .response(assertionCredential)
                                            .build());
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
        if (!result.isSuccess() || !result.isUserVerified()) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        SysUserPasskeyPo row = findByCredentialId(result.getCredentialId().getBytes());
        if (row == null || !userId.equals(row.getUserId())) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED).toException();
        }
        SysUserPasskeyPo patch = new SysUserPasskeyPo();
        patch.setId(row.getId());
        patch.setSignCount(result.getSignatureCount());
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

    private RelyingParty relyingParty() {
        RelyingPartyIdentity identity =
                RelyingPartyIdentity.builder()
                        .id(properties.getPasskey().getRpId())
                        .name(properties.getPasskey().getRpName())
                        .build();
        return RelyingParty.builder()
                .identity(identity)
                .credentialRepository(credentialRepository())
                .origins(
                        properties.getPasskey().getAllowedOrigins().stream()
                                .filter(origin -> origin != null && !origin.isBlank())
                                .collect(Collectors.toSet()))
                .attestationConveyancePreference(AttestationConveyancePreference.NONE)
                .allowUntrustedAttestation(true)
                .validateSignatureCounter(true)
                .build();
    }

    private CredentialRepository credentialRepository() {
        return new CredentialRepository() {
            @Override
            public Set<PublicKeyCredentialDescriptor> getCredentialIdsForUsername(String username) {
                SysUserPo user = findUserByUsername(username);
                if (user == null) return Set.of();
                return descriptors(passkeyRows(user.getId())).stream().collect(Collectors.toSet());
            }

            @Override
            public Optional<ByteArray> getUserHandleForUsername(String username) {
                SysUserPo user = findUserByUsername(username);
                return user == null ? Optional.empty() : Optional.of(userHandle(user.getId()));
            }

            @Override
            public Optional<String> getUsernameForUserHandle(ByteArray userHandle) {
                Integer userId = parseUserHandle(userHandle);
                if (userId == null) return Optional.empty();
                SysUserPo user = sysUserMapper.selectById(userId);
                return user == null ? Optional.empty() : Optional.of(user.getUsername());
            }

            @Override
            public Optional<RegisteredCredential> lookup(
                    ByteArray credentialId, ByteArray userHandle) {
                SysUserPasskeyPo row = findByCredentialId(credentialId.getBytes());
                Integer userId = parseUserHandle(userHandle);
                if (row == null || userId == null || !userId.equals(row.getUserId())) {
                    return Optional.empty();
                }
                return Optional.of(toRegisteredCredential(row));
            }

            @Override
            public Set<RegisteredCredential> lookupAll(ByteArray userHandle) {
                Integer userId = parseUserHandle(userHandle);
                if (userId == null) return Set.of();
                return passkeyRows(userId).stream()
                        .map(PasskeyServiceImpl.this::toRegisteredCredential)
                        .collect(Collectors.toSet());
            }
        };
    }

    private RegisteredCredential toRegisteredCredential(SysUserPasskeyPo row) {
        return RegisteredCredential.builder()
                .credentialId(new ByteArray(row.getCredentialId()))
                .userHandle(userHandle(row.getUserId()))
                .publicKeyCose(new ByteArray(row.getPublicKey()))
                .signatureCount(row.getSignCount() == null ? 0L : row.getSignCount())
                .transports(parseTransports(row.getTransports()))
                .backupEligible(row.getBackupEligible())
                .backupState(row.getBackupState())
                .build();
    }

    private PublicKeyCredentialCreationOptions registrationRequestOptions(
            SysUserPo user, String challengeBase64Url) {
        return PublicKeyCredentialCreationOptions.builder()
                .rp(
                        RelyingPartyIdentity.builder()
                                .id(properties.getPasskey().getRpId())
                                .name(properties.getPasskey().getRpName())
                                .build())
                .user(userIdentity(user))
                .challenge(byteArrayFromBase64Url(challengeBase64Url))
                .pubKeyCredParams(
                        List.of(
                                PublicKeyCredentialParameters.ES256,
                                PublicKeyCredentialParameters.RS256))
                .attestation(AttestationConveyancePreference.NONE)
                .authenticatorSelection(
                        AuthenticatorSelectionCriteria.builder()
                                .residentKey(ResidentKeyRequirement.PREFERRED)
                                .userVerification(UserVerificationRequirement.REQUIRED)
                                .build())
                .excludeCredentials(Set.copyOf(descriptors(passkeyRows(user.getId()))))
                .build();
    }

    private AssertionRequest assertionRequest(SysUserPo user, String challengeBase64Url) {
        List<PublicKeyCredentialDescriptor> descriptors = descriptors(passkeyRows(user.getId()));
        PublicKeyCredentialRequestOptions options =
                PublicKeyCredentialRequestOptions.builder()
                        .challenge(byteArrayFromBase64Url(challengeBase64Url))
                        .rpId(properties.getPasskey().getRpId())
                        .allowCredentials(descriptors)
                        .userVerification(UserVerificationRequirement.REQUIRED)
                        .build();
        return AssertionRequest.builder()
                .publicKeyCredentialRequestOptions(options)
                .username(user.getUsername())
                .build();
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

    private PublicKeyCredential<?, ?> parseRegistrationCredential(PasskeyCredentialDto dto) {
        try {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("clientDataJSON", dto.clientDataJSON());
            response.put("attestationObject", dto.attestationObject());
            if (dto.transports() != null) {
                response.put("transports", dto.transports());
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", dto.id());
            body.put("rawId", dto.rawId());
            body.put(
                    "type", dto.type() == null || dto.type().isBlank() ? "public-key" : dto.type());
            body.put("response", response);
            body.put("clientExtensionResults", Map.of());
            String json = objectMapper.writeValueAsString(body);
            return PublicKeyCredential.parseRegistrationResponseJson(json);
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
    }

    private PublicKeyCredential<?, ?> parseAssertionCredential(PasskeyCredentialDto dto) {
        try {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("clientDataJSON", dto.clientDataJSON());
            response.put("authenticatorData", dto.authenticatorData());
            response.put("signature", dto.signature());
            if (dto.userHandle() != null && !dto.userHandle().isBlank()) {
                response.put("userHandle", dto.userHandle());
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", dto.id());
            body.put("rawId", dto.rawId());
            body.put(
                    "type", dto.type() == null || dto.type().isBlank() ? "public-key" : dto.type());
            body.put("response", response);
            body.put("clientExtensionResults", Map.of());
            return PublicKeyCredential.parseAssertionResponseJson(
                    objectMapper.writeValueAsString(body));
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_VERIFICATION_FAILED)
                    .cause(e)
                    .toException();
        }
    }

    private Map<String, Object> publicKeyMap(String json) {
        try {
            Map<?, ?> root = objectMapper.readValue(json, Map.class);
            Object publicKey = root.get("publicKey");
            @SuppressWarnings("unchecked")
            Map<String, Object> result =
                    publicKey instanceof Map<?, ?> map
                            ? (Map<String, Object>) map
                            : (Map<String, Object>) root;
            return result;
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CONFIG_INVALID)
                    .cause(e)
                    .toException();
        }
    }

    private UserIdentity userIdentity(SysUserPo user) {
        return UserIdentity.builder()
                .name(user.getUsername())
                .displayName(
                        user.getDisplayName() == null || user.getDisplayName().isBlank()
                                ? user.getUsername()
                                : user.getDisplayName())
                .id(userHandle(user.getId()))
                .build();
    }

    private List<PublicKeyCredentialDescriptor> descriptors(List<SysUserPasskeyPo> rows) {
        return rows.stream()
                .map(
                        row ->
                                PublicKeyCredentialDescriptor.builder()
                                        .id(new ByteArray(row.getCredentialId()))
                                        .type(PublicKeyCredentialType.PUBLIC_KEY)
                                        .transports(parseTransports(row.getTransports()))
                                        .build())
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

    private SysUserPo findUserByUsername(String username) {
        return sysUserMapper.selectOne(
                Wrappers.<SysUserPo>lambdaQuery().eq(SysUserPo::getUsername, username));
    }

    private static int tokenVersion(SysUserPo user) {
        return user.getTokenVersion() == null ? 0 : user.getTokenVersion();
    }

    private static ByteArray userHandle(Integer userId) {
        return new ByteArray(String.valueOf(userId).getBytes(StandardCharsets.UTF_8));
    }

    private static Integer parseUserHandle(ByteArray userHandle) {
        try {
            return Integer.valueOf(new String(userHandle.getBytes(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static ByteArray randomByteArray() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return new ByteArray(bytes);
    }

    private static ByteArray byteArrayFromBase64Url(String value) {
        try {
            return ByteArray.fromBase64Url(value);
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSKEY_CHALLENGE_INVALID)
                    .cause(e)
                    .toException();
        }
    }

    private static Set<AuthenticatorTransport> parseTransports(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        Set<AuthenticatorTransport> result = new java.util.LinkedHashSet<>();
        for (String item : value.split(",")) {
            if (!item.isBlank()) {
                try {
                    result.add(AuthenticatorTransport.of(item.trim()));
                } catch (RuntimeException ignored) {
                    // 无法识别的历史传输方式不影响断言验证的其他校验。
                }
            }
        }
        return result;
    }

    private static String joinTransports(Set<AuthenticatorTransport> transports) {
        if (transports == null || transports.isEmpty()) {
            return null;
        }
        return transports.stream()
                .map(AuthenticatorTransport::getId)
                .sorted()
                .collect(Collectors.joining(","));
    }
}
