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
package io.github.malonetalk.helper.cli;

import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.ClientCompatibilityProperties;
import io.github.malonetalk.utils.CliVersionUtils;
import java.util.Optional;

/** 外部客户端 User-Agent 版本兼容性校验规则。 */
public final class ClientVersionValidator {
    private ClientVersionValidator() {}

    /** 按 User-Agent 中的客户端类型和版本校验最低兼容版本。 */
    public static void validate(String userAgent, ClientCompatibilityProperties properties) {
        AgentClient client = AgentClient.fromUserAgent(userAgent);
        if (client == AgentClient.DSH) {
            validateVersion(
                    "data-agent-dsh",
                    "@malone-talk/data-agent-dsh",
                    AgentClient.dshVersion(userAgent),
                    properties.getMinDshVersion());
            validateVersion(
                    "data-agent-cli",
                    "data-agent-cli",
                    AgentClient.cliVersion(userAgent),
                    properties.getMinCliVersion());
            return;
        }
        validateVersion(
                "data-agent-cli",
                "data-agent-cli",
                AgentClient.cliVersion(userAgent),
                properties.getMinCliVersion());
    }

    private static void validateVersion(
            String product,
            String upgradeTarget,
            Optional<String> rawVersion,
            String minimumVersion) {
        Optional<CliVersionUtils.SemanticVersion> version =
                rawVersion.flatMap(CliVersionUtils::parse);
        if (version.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.CLIENT_VERSION_INVALID).toException();
        }
        CliVersionUtils.SemanticVersion minimum =
                CliVersionUtils.parse(minimumVersion)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Invalid client minimum version configuration: "
                                                        + minimumVersion));
        if (version.get().compareTo(minimum) < 0) {
            throw BusinessErrorBuilder.forType(ErrorType.CLIENT_VERSION_UNSUPPORTED)
                    .message(
                            "The "
                                    + product
                                    + " version is below the minimum required version "
                                    + minimumVersion
                                    + ". Upgrade "
                                    + upgradeTarget
                                    + " and retry.")
                    .hint("请升级 " + upgradeTarget + " 到 " + minimumVersion + " 或更高版本后再重试。")
                    .toException();
        }
    }
}
