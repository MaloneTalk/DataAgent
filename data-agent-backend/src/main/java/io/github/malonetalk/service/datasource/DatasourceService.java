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

import io.github.malonetalk.enums.DatasourceTestStatus;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.dto.DatasourceDto;

/** 数据源维护业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceService {

    /** 校验数据源类型并实际验证连接，成功后保存外部数据库配置；初始状态为停用，测试状态为成功。 */
    void save(DatasourceDto request);

    /** 更新外部数据库配置，密码和连接 URL 留空时保留原值，可显式清除可选 URL。保存后清空测试状态并释放连接池，CSV 托管数据源不可修改。 */
    void update(Integer id, DatasourceDto request);

    /** 确认数据源存在且非 CSV 托管类型后删除记录并释放其连接池；调用入口负责数据源删除权限。 */
    void deleteById(Integer id);

    /** 将指定数据源最近一次连接检测结果写入测试状态字段；不修改连接配置或启停状态，写入失败时报错。 */
    void updateTestStatus(Integer id, DatasourceTestStatus status);

    /** 确认数据源存在后更新其启用或停用状态；不重新测试连接，调用入口负责数据源状态管理权限。 */
    void updateStatus(Integer id, Status status);
}
