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
package io.github.malonetalk.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.model.bo.MetricChoiceBo.Prompt;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.metric.MetricClarificationService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MetricClarificationHookTest {
    private final ToolCallContext context =
            ToolCallContext.builder()
                    .sessionId("session-1")
                    .userId(7)
                    .datasourceIds(List.of(1))
                    .build();
    private final MetricClarificationService clarification = mock(MetricClarificationService.class);
    private final MetricClarificationHook hook =
            new MetricClarificationHook(context, clarification);

    @Test
    void replacesQuestionAndPreservesToolCallIdentityAndMetadata() {
        var original =
                ToolUseBlock.builder()
                        .id("call-1")
                        .name(ToolCallConstants.ASK_USER)
                        .input(Map.of("question", "Please confirm the metric."))
                        .metadata(Map.of("source", "model"))
                        .build();
        String question = "Should sales use the ordered amount or the amount paid?";
        when(clarification.prepareQuestion(context, original.getId()))
                .thenReturn(Optional.of(Prompt.ask(question)));

        var result = hook.onEvent(reasoningEvent(original)).block();
        var updated =
                assertInstanceOf(
                        ToolUseBlock.class, result.getReasoningMessage().getContent().get(0));

        assertEquals(Map.of("question", question), updated.getInput());
        assertEquals(original.getId(), updated.getId());
        assertEquals(original.getName(), updated.getName());
        assertEquals(original.getMetadata(), updated.getMetadata());
    }

    @Test
    void preservesOriginalQuestionWhenNoMetricClarificationIsPending() {
        var original =
                ToolUseBlock.builder()
                        .id("call-1")
                        .name(ToolCallConstants.ASK_USER)
                        .input(Map.of("question", "Which month should I use?"))
                        .build();
        when(clarification.prepareQuestion(context, original.getId())).thenReturn(Optional.empty());

        var result = hook.onEvent(reasoningEvent(original)).block();
        var unchanged =
                assertInstanceOf(
                        ToolUseBlock.class, result.getReasoningMessage().getContent().get(0));

        assertEquals(original.getInput(), unchanged.getInput());
    }

    @Test
    void preservesTextAndOtherToolCallsInOrderWithoutPreparingAQuestion() {
        var text = TextBlock.builder().text("I will check the sales definition.").build();
        var lookup =
                ToolUseBlock.builder()
                        .id("call-2")
                        .name("get_metric_caliber")
                        .input(Map.of("hint", "sales"))
                        .build();

        var result = hook.onEvent(reasoningEvent(text, lookup)).block();

        assertEquals(List.of(text, lookup), result.getReasoningMessage().getContent());
        verifyNoInteractions(clarification);
    }

    private PostReasoningEvent reasoningEvent(ContentBlock... content) {
        var message = Msg.builder().role(MsgRole.ASSISTANT).content(content).build();
        return new PostReasoningEvent(mock(Agent.class), "test-model", null, message);
    }
}
