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
package io.github.malonetalk.model.bo;

import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record ThirdPartyAuthProviderBo(
        Integer id,
        String code,
        String displayName,
        String iconUrl,
        String status,
        ThirdPartyAuthAdapterType adapter,
        String authorizationUri,
        String tokenUri,
        String userInfoUri,
        String clientId,
        boolean clientSecretConfigured,
        String scopes,
        String tokenRequestFormat,
        String tokenAuthMethod,
        String tokenClientIdParam,
        String tokenClientSecretParam,
        String tokenGrantTypeParam,
        String tokenRedirectUriParam,
        String tokenAccessTokenField,
        String userInfoTokenHeader,
        String userInfoTokenPrefix,
        String subjectFields,
        String displayNameFields,
        String description,
        String callbackUrl,
        LocalDateTime createTime,
        LocalDateTime updateTime) {}
