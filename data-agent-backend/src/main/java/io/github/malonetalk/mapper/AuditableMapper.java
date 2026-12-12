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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import io.github.malonetalk.model.po.BasePo;
import org.apache.ibatis.annotations.Param;

/**
 * 项目基础 Mapper：约束实体为 {@link BasePo} 子类，复用审计字段与逻辑删除配置。
 *
 * <p>{@code update(wrapper)} 使用空实体触发审计填充；按条件删除沿用 MyBatis-Plus 原生单条
 * SQL，完整保留调用方的过滤条件，不先查询主键再删除。
 *
 * <p>原生 {@code delete(wrapper)} 的逻辑删除不自动填充审计字段。需要删除审计且已知主键时，
 * 使用 MyBatis-Plus 原生 {@code deleteById} 或 {@code deleteByIds} 的审计填充路径。
 */
public interface AuditableMapper<T extends BasePo> extends BaseMapper<T> {

    @Override
    default int update(@Param(Constants.WRAPPER) Wrapper<T> updateWrapper) {
        // 空实体只用于触发审计填充；实体默认值或 ALWAYS 更新字段也会参与 SET，须避免误写业务列。
        return update(tableInfo().newInstance(), updateWrapper);
    }

    private TableInfo tableInfo() {
        Class<?> entityClass =
                ReflectionKit.getSuperClassGenericType(getClass(), BaseMapper.class, 0);
        return TableInfoHelper.getTableInfo(entityClass);
    }
}
