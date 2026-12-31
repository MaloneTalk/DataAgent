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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.bo.ThirdPartyAuthProviderBo;
import io.github.malonetalk.model.bo.ThirdPartyProviderBo;
import io.github.malonetalk.model.dto.ThirdPartyAuthProviderRequest;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import java.util.List;
import java.util.Set;

/** 管理员维护第三方认证平台配置的业务契约；具体协议由 adapter 类型对应的适配器执行。 */
public interface ThirdPartyAuthProviderService {

    /** 返回全部第三方登录平台配置，供管理员列表展示。 */
    List<ThirdPartyAuthProviderBo> findAll();

    /** 按 ID 读取平台配置；不存在时抛出资源不存在错误。 */
    ThirdPartyAuthProviderBo requireById(Integer id);

    /** 校验平台标识唯一、URL 和参数配置合法且密钥非空后创建平台，初始状态为启用。 */
    ThirdPartyAuthProviderBo create(ThirdPartyAuthProviderRequest request);

    /** 更新平台配置；code 不可修改，clientSecret 为空时保留原密文。 */
    ThirdPartyAuthProviderBo update(Integer id, ThirdPartyAuthProviderRequest request);

    /** 启用或停用平台配置；停用后不能发起登录或新绑定，历史绑定仍可解绑。 */
    void updateStatus(Integer id, Status status);

    /** 删除未被任何用户绑定的平台配置；存在有效绑定时拒绝。 */
    void deleteById(Integer id);

    /** 返回启用平台列表，供登录页动态展示。 */
    List<ThirdPartyProviderBo> findEnabledProviders();

    /** 返回当前启用平台的稳定标识集合，供校验用户是否仍有可用的第三方登录方式。 */
    Set<String> enabledProviderCodes();

    /** 返回启用平台的通用认证上下文（含解密配置和回调地址）；平台停用、不存在或配置不完整时拒绝。 */
    ThirdPartyAuthContextBo requireEnabledConfig(String provider);

    /** 在调用方事务内锁定平台配置行并返回启用执行配置，用于串行化绑定/解绑检查。 */
    ThirdPartyAuthContextBo lockEnabledConfig(String provider);

    /** 按平台标识读取显示名用于历史绑定展示；配置不存在时回退为平台标识。 */
    String resolveDisplayName(String provider);

    /** 根据平台标识和全局公网地址生成回调地址预览；未配置公网地址时返回空串。 */
    String previewCallbackUrl(String code);

    /** 在调用方事务内锁定平台配置行用于解绑串行化；平台已删除或不存在时不做额外限制。 */
    void lockProvider(String provider);
}
