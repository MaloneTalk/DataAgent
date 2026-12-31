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
package io.github.malonetalk.spi.identity;

import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import java.util.Map;

/**
 * 第三方认证协议适配器契约。
 *
 * <p>核心登录/绑定流程负责 state、一次性交换码、本地账号绑定和 JWT；适配器只负责平台授权跳转与回调身份解析。
 * 后续企业微信、CAS、SAML 等非标准流程通过实现该接口接入，不改核心绑定逻辑。
 */
public interface ThirdPartyAuthAdapter {

    /** 稳定适配器类型，对应平台配置中的 adapter 字段。 */
    ThirdPartyAuthAdapterType type();

    /** 使用平台上下文和一次性 state 生成授权跳转地址及需要保存到 state 的附加属性。 */
    ThirdPartyAuthStartBo startAuthorization(ThirdPartyAuthContextBo context, String state);

    /** 使用回调参数和 state 附加属性解析第三方身份；失败时抛出业务异常。 */
    ThirdPartyIdentityBo exchangeIdentity(
            ThirdPartyAuthContextBo context,
            Map<String, String> callbackParameters,
            Map<String, String> stateAttributes);
}
