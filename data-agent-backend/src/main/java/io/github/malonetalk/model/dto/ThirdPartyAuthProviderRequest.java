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
package io.github.malonetalk.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 管理员维护标准 OAuth2 第三方登录平台的请求；clientSecret 更新时留空表示保留原值。 */
public record ThirdPartyAuthProviderRequest(
        @NotBlank(message = "code 不能为空")
                @Pattern(
                        regexp = "^[a-z0-9][a-z0-9_-]{0,31}$",
                        message = "code 只能包含小写字母、数字、下划线和短横线，长度不超过 32")
                String code,
        @NotBlank(message = "displayName 不能为空") @Size(max = 64) String displayName,
        @Size(max = 512) String iconUrl,
        @NotBlank(message = "authorizationUri 不能为空") @Size(max = 1000) String authorizationUri,
        @NotBlank(message = "tokenUri 不能为空") @Size(max = 1000) String tokenUri,
        @NotBlank(message = "userInfoUri 不能为空") @Size(max = 1000) String userInfoUri,
        @NotBlank(message = "clientId 不能为空") @Size(max = 255) String clientId,
        @Size(max = 500) String clientSecret,
        @Size(max = 1000) String scopes,
        @Size(max = 16) String tokenRequestFormat,
        @Size(max = 32) String tokenAuthMethod,
        @Size(max = 64) String tokenClientIdParam,
        @Size(max = 64) String tokenClientSecretParam,
        @Size(max = 64) String tokenGrantTypeParam,
        @Size(max = 64) String tokenRedirectUriParam,
        @Size(max = 255) String tokenAccessTokenField,
        @Size(max = 128) String userInfoTokenHeader,
        @Size(max = 32) String userInfoTokenPrefix,
        @NotBlank(message = "subjectFields 不能为空") @Size(max = 500) String subjectFields,
        @Size(max = 500) String displayNameFields,
        @Size(max = 500) String description,
        @Size(max = 32) String adapter,
        Boolean clearClientSecret) {}
