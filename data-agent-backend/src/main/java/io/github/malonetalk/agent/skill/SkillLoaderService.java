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
package io.github.malonetalk.agent.skill;

import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.tool.Toolkit;

/** 从配置的来源加载 Skill 并绑定工具能力。 */
public interface SkillLoaderService {
    /** 加载文件、Git、Classpath 及指定名称的 Nacos Skill，组成绑定给定 Toolkit 的 SkillBox。 */
    SkillBox createSkillBox(Toolkit toolkit);
}
