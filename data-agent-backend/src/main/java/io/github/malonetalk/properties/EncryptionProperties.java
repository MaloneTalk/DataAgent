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

import io.github.malonetalk.annotation.Base64Encoded;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 凭证加密主密钥配置。主密钥只放在外部配置（环境变量或受限制访问的配置文件），
 * 不进入数据库，也不提交到 Git；配置后不应随意修改，否则历史密文无法解密。
 */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "data-agent.encryption")
public class EncryptionProperties {

    /** 32 字节随机值的 Base64 编码；为空时后端启动失败（fail-closed）。 */
    @NotBlank
    @Base64Encoded(bytes = 32, message = "DATA_AGENT_MASTER_KEY 必须是 32 字节随机值的 Base64 编码")
    private String masterKey = "";
}
