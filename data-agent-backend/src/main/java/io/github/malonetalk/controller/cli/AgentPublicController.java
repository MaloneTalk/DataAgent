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
package io.github.malonetalk.controller.cli;

import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.helper.cli.ClientVersionValidator;
import io.github.malonetalk.model.vo.CliMetaVo;
import io.github.malonetalk.model.vo.CliSkillVo;
import io.github.malonetalk.properties.ClientCompatibilityProperties;
import io.github.malonetalk.service.agent.CliGuideService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 外部 CLI 的公开只读元信息接口；不需要 PAT，也不包含用户数据。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/public")
public class AgentPublicController {
    private final CliGuideService cliGuideService;
    private final ClientCompatibilityProperties compatibilityProperties;

    /** 返回当前后端内置的指南片段，由客户端与本地固定内容拼接；按 User-Agent 选择客户端格式。 */
    @GetMapping("/skill")
    public CliSkillVo skill(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletResponse response) {
        ClientVersionValidator.validate(userAgent, compatibilityProperties);
        response.setHeader(HttpHeaders.VARY, HttpHeaders.USER_AGENT);
        return new CliSkillVo(cliGuideService.skill(AgentClient.fromUserAgent(userAgent)));
    }

    /** 按客户端类型返回当前后端要求的最低版本和可选能力标识。 */
    @GetMapping("/meta")
    public CliMetaVo meta(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        String minVersion =
                AgentClient.fromUserAgent(userAgent) == AgentClient.DSH
                        ? cliGuideService.minDshVersion()
                        : cliGuideService.minCliVersion();
        return new CliMetaVo(minVersion, cliGuideService.features());
    }
}
