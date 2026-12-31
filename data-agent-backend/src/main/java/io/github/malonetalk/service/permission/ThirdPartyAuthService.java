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

import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.ThirdPartyCallbackResultBo;
import io.github.malonetalk.model.bo.ThirdPartyProviderBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserIdentityBo;
import java.util.List;
import java.util.Map;

/** 第三方标准 OAuth2 绑定登录业务契约；第三方账号仅作为本地账号的绑定方式。 */
public interface ThirdPartyAuthService {

    /** 返回已启用的第三方登录平台，供登录页和绑定页动态展示。 */
    List<ThirdPartyProviderBo> providers();

    /** 为启用平台生成绑定当前浏览器 flowId 的登录 state 并返回第三方授权地址。 */
    String loginAuthorizationUrl(String provider, String flowId);

    /** 为当前已登录本地账号生成绑定当前 userId 和浏览器 flowId 的 state 及授权地址。 */
    String bindAuthorizationUrl(UserContextBo user, String provider, String flowId);

    /** 消费回调 state 并校验 flowId 后交给适配器换身份：登录返回一次性交换码，绑定完成绑定。 */
    ThirdPartyCallbackResultBo callback(
            String provider,
            Map<String, String> callbackParameters,
            String flowId,
            String clientIp);

    /** 消费一次性交换码并校验 flowId，为已绑定本地账号签发 JWT；账号禁用或交换码失效时拒绝。 */
    LoginBo exchange(String exchangeCode, String flowId, String clientIp, String userAgent);

    /** 列出指定本地账号已绑定的第三方身份。 */
    List<UserIdentityBo> bindings(Integer userId);

    /** 解除当前本地账号在指定平台的绑定，解绑后仍可通过本地密码登录。 */
    void unbind(UserContextBo user, String provider);
}
