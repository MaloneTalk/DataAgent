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
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 二次验证 step-up、TOTP、Passkey 和 CLI 浏览器验证会话配置。 */
@Data
@Component
@ConfigurationProperties(prefix = "auth.second-factor")
public class SecondFactorProperties {

    /** 是否开启整个项目的二次验证机制；关闭后敏感操作不再要求 step-up。 */
    private boolean enabled = true;

    /** step-up JWT 有效期；客户端在有效期内复用短时证明。 */
    private Duration stepUpTtl = Duration.ofMinutes(30);

    /** TOTP otpauth URI 中展示的签发者名称。 */
    private String totpIssuer = "DataAgent";

    /** 是否强制超级管理员启用二次验证；默认开启。 */
    private boolean forceSuperAdmin = true;

    /** 浏览器验证页面的外部基地址；留空时回退到 third-party-auth.public-base-url。 */
    private String publicBaseUrl = "";

    /** CLI/外部 Agent 浏览器验证会话有效期。 */
    private Duration verificationSessionTtl = Duration.ofMinutes(5);

    private Passkey passkey = new Passkey();

    /** Passkey/WebAuthn 全局开关与依赖方配置；默认关闭。 */
    @Data
    public static class Passkey {
        private boolean enabled = false;
        private String rpId = "";
        private String rpName = "Data Agent";
        private List<String> allowedOrigins = new ArrayList<>();
        private Duration challengeTtl = Duration.ofMinutes(5);
        private int maxCredentialsPerUser = 10;
    }
}
