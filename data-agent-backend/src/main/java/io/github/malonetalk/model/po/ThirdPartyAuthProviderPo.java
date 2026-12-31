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
package io.github.malonetalk.model.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 管理员维护的标准 OAuth2 第三方登录平台配置；clientSecret 保存密文。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("third_party_auth_provider")
public class ThirdPartyAuthProviderPo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String code;
    private String displayName;
    private String iconUrl;
    private String status;
    private String adapter;
    private String authorizationUri;
    private String tokenUri;
    private String userInfoUri;
    private String clientId;
    private String clientSecret;
    private String scopes;
    private String tokenRequestFormat;
    private String tokenAuthMethod;
    private String tokenClientIdParam;
    private String tokenClientSecretParam;
    private String tokenGrantTypeParam;
    private String tokenRedirectUriParam;
    private String tokenAccessTokenField;
    private String userInfoTokenHeader;
    private String userInfoTokenPrefix;
    private String subjectFields;
    private String displayNameFields;
    private String description;
}
