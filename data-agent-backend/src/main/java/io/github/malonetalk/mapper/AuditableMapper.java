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
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.enums.SqlMethod;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.MybatisUtils;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import io.github.malonetalk.model.po.BasePo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.reflection.SystemMetaObject;

/**
 * 项目基础 Mapper：约束实体为 {@link BasePo} 子类，从而复用其审计字段与逻辑删除配置。
 *
 * <p>补齐 MP 的 wrapper-only 写路径（无实体参数，{@code MetaObjectHandler} 不会触发）：
 * <ul>
 *   <li>{@code update(wrapper)}：塞入空实体，交由审计填充；
 *   <li>逻辑删除：先按条件查出主键，再走 {@code deleteByIds}（MP 原生带审计）；
 *   <li>物理删除：直接执行 MP 映射的 DELETE，在一条 SQL 内保留全部过滤条件。
 * </ul>
 */
public interface AuditableMapper<T extends BasePo> extends BaseMapper<T> {

    @Override
    default int update(@Param(Constants.WRAPPER) Wrapper<T> updateWrapper) {
        // 空实体只用于触发审计填充；实体默认值或 ALWAYS 更新字段也会参与 SET，须避免误写业务列。
        return update(tableInfo().newInstance(), updateWrapper);
    }

    @Override
    default int delete(@Param(Constants.WRAPPER) Wrapper<T> queryWrapper) {
        if (!tableInfo().isWithLogicDelete()) {
            // 旧表通过 excludeProperty 排除了逻辑删除列；沿用原物理删除，避免查主键后丢失并发条件。
            var proxy = MybatisUtils.getMapperProxy(this);
            return proxy.getSqlSession()
                    .delete(
                            proxy.getMapperInterface().getName()
                                    + "."
                                    + SqlMethod.DELETE.getMethod(),
                            Collections.singletonMap(Constants.WRAPPER, queryWrapper));
        }
        List<T> matched = selectList(keyProjection(queryWrapper));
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

    /** Clone query wrappers so projecting the primary key never changes a reusable caller query. */
    @SuppressWarnings("unchecked")
    private Wrapper<T> keyProjection(Wrapper<T> queryWrapper) {
        if (queryWrapper == null) {
            return new QueryWrapper<T>().select(tableInfo().getKeyColumn());
        }
        if (queryWrapper instanceof QueryWrapper<T> query) {
            return query.clone().select(tableInfo().getKeyColumn());
        }
        if (queryWrapper instanceof LambdaQueryWrapper<T> query) {
            // MP 的字段筛选始终保留主键；排除其余字段即可得到仅主键投影。
            return query.clone().select((Class<T>) tableInfo().getEntityType(), field -> false);
        }
        // Custom wrapper implementations may carry their own projection contract.
        return queryWrapper;
    }

    private TableInfo tableInfo() {
        Class<?> entityClass =
                ReflectionKit.getSuperClassGenericType(getClass(), BaseMapper.class, 0);
        return TableInfoHelper.getTableInfo(entityClass);
    }
}
