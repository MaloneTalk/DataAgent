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
package io.github.malonetalk.properties;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 第三方标准 OAuth2 登录的全局配置；平台本身由管理员在数据库中维护。 */
@Data
@Component
@ConfigurationProperties(prefix = "third-party-auth")
public class ThirdPartyAuthProperties {

    /** 前端与 /api 共同暴露的外部访问基地址，用于生成 OAuth2 回调地址和前端跳转地址。 */
    private String publicBaseUrl = "";

    /** 前端统一认证结果页路径；前端根据 result 参数决定后续业务路由。 */
    private String frontendResultPath = "/oauth/callback";

    private Duration stateTtl = Duration.ofMinutes(10);

    private Duration exchangeCodeTtl = Duration.ofMinutes(2);

    private long stateMaxEntries = 10_000;

    private long exchangeCodeMaxEntries = 10_000;

    /** 允许使用 http 的第三方端点主机白名单，逗号分隔；默认仅本机开发地址。 */
    private String allowedHttpHosts = "localhost,127.0.0.1,::1";

    /** 允许解析到私网/回环地址的端点主机白名单，逗号分隔；用于显式放行内网自建 IdP。 */
    private String allowedPrivateHosts = "";

    private Duration connectTimeout = Duration.ofSeconds(5);

    private Duration readTimeout = Duration.ofSeconds(15);
}
