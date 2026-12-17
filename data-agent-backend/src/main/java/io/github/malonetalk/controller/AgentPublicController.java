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
package io.github.malonetalk.controller;

import io.github.malonetalk.model.vo.CliMetaVo;
import io.github.malonetalk.model.vo.CliSkillVo;
import io.github.malonetalk.service.agent.CliGuideService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 外部 CLI 的公开只读元信息接口；不需要 PAT，也不包含用户数据。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/public/agent")
public class AgentPublicController {
    private final CliGuideService cliGuideService;

    /** 返回当前后端内置的指南片段，由 CLI 与本地固定内容拼接。 */
    @GetMapping("/skill")
    public CliSkillVo skill() {
        return new CliSkillVo(cliGuideService.skill());
    }

    /** 返回语义层维护向外部 Agent 暴露的指南片段。 */
    @GetMapping("/maintenance/skill")
    public CliSkillVo maintenanceSkill() {
        return new CliSkillVo(cliGuideService.maintenanceSkill());
    }

    /** 返回当前后端要求的最低 CLI 版本和可选能力标识。 */
    @GetMapping("/meta")
    public CliMetaVo meta() {
        return new CliMetaVo(cliGuideService.minCliVersion(), cliGuideService.features());
    }
}
