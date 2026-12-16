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

import io.github.malonetalk.model.vo.VersionVo;
import io.github.malonetalk.properties.VersionProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 公开只读的后端运行版本；镜像构建注入值优先，本地开发回退到 Maven build-info。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/version")
public class VersionController {
    private final VersionProperties properties;
    private final ObjectProvider<BuildProperties> buildProperties;

    @GetMapping
    public VersionVo version() {
        String version = properties.getVersion();
        if (!StringUtils.hasText(version)) {
            BuildProperties build = buildProperties.getIfAvailable();
            version = build == null ? null : build.getVersion();
        }
        if (!StringUtils.hasText(version)) {
            version = "unknown";
        }
        String revision =
                StringUtils.hasText(properties.getRevision()) ? properties.getRevision() : null;
        return new VersionVo(version, revision);
    }
}
