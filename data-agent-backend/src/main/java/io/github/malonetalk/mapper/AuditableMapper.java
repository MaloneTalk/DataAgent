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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import io.github.malonetalk.model.po.BasePo;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.reflection.SystemMetaObject;

/**
 * 项目基础 Mapper：约束实体为 {@link BasePo} 子类，复用审计字段与逻辑删除配置。
 *
 * <p>{@code update(wrapper)} 使用空实体触发审计填充。
 *
 * <p>{@code delete(wrapper)} 为兼容既有 wrapper 删除调用，先按条件查询主键再交给
 * {@code deleteByIds}，以触发 MyBatis-Plus 逻辑删除的审计填充。该行为是 AGENTS.md 约定的
 * 持久层例外，不要改回不填充审计字段的原生单条删除；由 AuditableMapperContractTest 保护。
 */
public interface AuditableMapper<T extends BasePo> extends BaseMapper<T> {

    @Override
    default int update(@Param(Constants.WRAPPER) Wrapper<T> updateWrapper) {
        // 空实体只用于触发审计填充；实体默认值或 ALWAYS 更新字段也会参与 SET，须避免误写业务列。
        return update(tableInfo().newInstance(), updateWrapper);
    }

    @Override
    default int delete(@Param(Constants.WRAPPER) Wrapper<T> queryWrapper) {
        // 审计例外：不能直接回退 BaseMapper.delete(wrapper)，否则逻辑删除不会填充修改人和时间。
        List<T> matched = selectList(queryWrapper);
        if (matched.isEmpty()) {
            return 0;
        }
        String keyProperty = tableInfo().getKeyProperty();
        List<Object> ids = new ArrayList<>(matched.size());
        for (T row : matched) {
            Object id = SystemMetaObject.forObject(row).getValue(keyProperty);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids.isEmpty() ? 0 : deleteByIds(ids);
    }

    private TableInfo tableInfo() {
        Class<?> entityClass =
                ReflectionKit.getSuperClassGenericType(getClass(), BaseMapper.class, 0);
        return TableInfoHelper.getTableInfo(entityClass);
    }
}
