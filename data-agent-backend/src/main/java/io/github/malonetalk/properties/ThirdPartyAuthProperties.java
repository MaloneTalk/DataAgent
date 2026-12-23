/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

    private Duration stateTtl = Duration.ofMinutes(10);

    private Duration exchangeCodeTtl = Duration.ofMinutes(2);

    private Duration connectTimeout = Duration.ofSeconds(5);

    private Duration readTimeout = Duration.ofSeconds(15);
}
