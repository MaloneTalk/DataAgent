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
package io.github.malonetalk.spi.identity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 标准 OAuth2 适配器使用的通用配置键；后续适配器可读取各自需要的键或扩展键。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ThirdPartyAuthSettingKeys {
    public static final String AUTHORIZATION_URI = "authorizationUri";
    public static final String TOKEN_URI = "tokenUri";
    public static final String USER_INFO_URI = "userInfoUri";
    public static final String CLIENT_ID = "clientId";
    public static final String CLIENT_SECRET = "clientSecret";
    public static final String SCOPES = "scopes";
    public static final String TOKEN_REQUEST_FORMAT = "tokenRequestFormat";
    public static final String TOKEN_AUTH_METHOD = "tokenAuthMethod";
    public static final String TOKEN_CLIENT_ID_PARAM = "tokenClientIdParam";
    public static final String TOKEN_CLIENT_SECRET_PARAM = "tokenClientSecretParam";
    public static final String TOKEN_GRANT_TYPE_PARAM = "tokenGrantTypeParam";
    public static final String TOKEN_REDIRECT_URI_PARAM = "tokenRedirectUriParam";
    public static final String TOKEN_ACCESS_TOKEN_FIELD = "tokenAccessTokenField";
    public static final String USER_INFO_TOKEN_HEADER = "userInfoTokenHeader";
    public static final String USER_INFO_TOKEN_PREFIX = "userInfoTokenPrefix";
    public static final String SUBJECT_FIELDS = "subjectFields";
    public static final String DISPLAY_NAME_FIELDS = "displayNameFields";
}
