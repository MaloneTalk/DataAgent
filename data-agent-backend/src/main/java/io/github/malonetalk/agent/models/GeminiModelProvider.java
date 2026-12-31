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
package io.github.malonetalk.agent.models;

import com.google.genai.types.HttpOptions;
import io.agentscope.core.model.GeminiChatModel;
import io.agentscope.core.model.Model;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.spi.model.ModelProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class GeminiModelProvider implements ModelProvider {
    @Override
    public String provider() {
        return "gemini";
    }

    @Override
    public Model createModel(ModelConfigBo config) {
        GeminiChatModel.Builder builder =
                GeminiChatModel.builder()
                        .apiKey(config.apiKey())
                        .modelName(config.modelName())
                        .streamEnabled(true);
        if (StringUtils.hasText(config.baseUrl())) {
            builder.httpOptions(HttpOptions.builder().baseUrl(config.baseUrl()).build());
        }
        return builder.build();
    }
}
