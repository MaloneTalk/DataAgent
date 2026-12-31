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
package io.github.malonetalk.service.csv;

import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.CsvImportPo;

/** 已领取 CSV 批次的数据导入和语义发布编排。 */
public interface CsvImportExecutionService {

    /**
     * 按提交人 actor 的当前导入和同步权限执行 task：IMPORTING 批次先写物理表，DATA_READY 批次直接发布语义。
     * 调用方先领取任务并建立审计身份；失去批次所有权时停止推进，其他异常交回调用方记录失败并补偿。
     */
    void execute(CsvImportPo task, UserContextBo actor) throws Exception;
}
