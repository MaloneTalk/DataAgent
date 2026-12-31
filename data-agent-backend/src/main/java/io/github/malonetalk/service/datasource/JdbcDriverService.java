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
package io.github.malonetalk.service.datasource;

import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import org.springframework.web.multipart.MultipartFile;

/** JDBC 驱动维护业务契约。 */
public interface JdbcDriverService {

    /** 从配置的 Maven 仓库解析并安装驱动及其运行时依赖；单一候选自动就绪，多候选等待选择驱动类。 */
    JdbcDriverBo install(JdbcDriverDto request);

    /** 上传自包含的 JDBC 驱动 jar/zip 包并异步扫描驱动类；无 Maven 坐标，文件需由管理员提供。 */
    JdbcDriverBo upload(MultipartFile file, String name, String description);

    /** 为待确认驱动选择并验证 java.sql.Driver 实现类，验证通过后标记为可用。 */
    JdbcDriverBo confirmDriverClass(Integer id, JdbcDriverClassDto request);

    /** 确认驱动未被任何数据源引用后删除驱动记录、文件及缓存类加载器。 */
    void deleteById(Integer id);
}
