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
package io.github.malonetalk.agent.tools.impls;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.utils.DateTimeUtils;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class DateInfoTool implements DataAgentTool {

    private static final String HOLIDAY_API_BASE_URL = "https://timor.tech/api/holiday/info";

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final HttpClient httpClient;
    private final ToolExceptionMapper toolExceptionMapper;

    @Autowired
    public DateInfoTool(ObjectMapper objectMapper, ToolExceptionMapper toolExceptionMapper) {
        this(
                objectMapper,
                Clock.systemDefaultZone(),
                HttpClient.newHttpClient(),
                toolExceptionMapper);
    }

    DateInfoTool(ObjectMapper objectMapper, Clock clock, HttpClient httpClient) {
        this(
                objectMapper,
                clock,
                httpClient,
                new ToolExceptionMapper(new ExceptionResponseMapper()));
    }

    @Tool(
            name = "get_date_info",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    查询日期、星期、周末、中国法定节假日、调休补班信息，以及可选的日期差。
                    相对日期先根据系统提示中的当前日期换算；查询今天可省略 start_date。
                    只有需要日期差时才传 end_date；按日历日计算，包含起始日、不包含结束日。
                    holidayDataAvailable=false 表示节假日来源不可用，不能将其当作已确认的节假日结论。
                    此工具提供日期辅助信息，不查询业务数据库。
                    """)
    public ToolResultBo getDateInfo(
            @ToolParam(
                            name = "start_date",
                            description = "yyyy-MM-dd 格式的起始日期；省略时使用指定时区的今天。",
                            required = false)
                    String startDate,
            @ToolParam(
                            name = "end_date",
                            description = "可选的 yyyy-MM-dd 格式结束日期，仅用于计算与 start_date 的日历日差。",
                            required = false)
                    String endDate,
            @ToolParam(
                            name = "timezone",
                            description = "可选的 IANA 时区，例如 Asia/Shanghai；默认 Asia/Shanghai。",
                            required = false)
                    String timezone) {
        return toolExceptionMapper.runResult(
                () ->
                        new ToolResultBo(
                                objectMapper.writeValueAsString(
                                        resolve(startDate, endDate, timezone)),
                                Map.of()));
    }

    DateInfo resolve(String startDateText, String endDateText, String timezoneText) {
        LocalDate startDate;
        Optional<LocalDate> endDate;
        // 先验证所有日期和时区输入，避免无效结束日期仍触发外部请求；输入错误统一走 WARN 摘要。
        try {
            ZoneId zoneId =
                    StringUtils.hasText(timezoneText)
                            ? ZoneId.of(timezoneText)
                            : DateTimeUtils.DEFAULT_ZONE;
            startDate =
                    StringUtils.hasText(startDateText)
                            ? DateTimeUtils.parseDate(startDateText)
                            : LocalDate.now(clock.withZone(zoneId));
            endDate =
                    Optional.ofNullable(endDateText)
                            .filter(StringUtils::hasText)
                            .map(DateTimeUtils::parseDate);
        } catch (DateTimeException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Use valid yyyy-MM-dd dates and an IANA timezone such as"
                                    + " Asia/Shanghai.")
                    .cause(exception)
                    .toException();
        }
        Optional<HolidayApiResponse> holidayApiResponse = queryHolidayApi(startDate);
        HolidayDetail holiday = holidayApiResponse.map(HolidayApiResponse::holiday).orElse(null);

        boolean legalHoliday = holiday != null && Boolean.TRUE.equals(holiday.holiday());
        // API returns holiday={holiday:false} only for adjusted workdays (调休补班);
        // regular non-holiday days return holiday=null.
        boolean adjustedWorkday = holiday != null && Boolean.FALSE.equals(holiday.holiday());
        boolean weekend = startDate.getDayOfWeek().getValue() >= 6;

        return DateInfo.builder()
                .date(startDate.toString())
                .weekday(startDate.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA))
                .holidayName(holiday != null ? holiday.name() : null)
                .dayType(dayType(legalHoliday, adjustedWorkday, weekend))
                .holidayDataAvailable(holidayApiResponse.isPresent())
                .dateDiff(endDate.map(date -> resolveDateDiff(startDate, date)).orElse(null))
                .build();
    }

    DateDiff resolveDateDiff(LocalDate startDate, LocalDate endDate) {
        long calendarDays = ChronoUnit.DAYS.between(startDate, endDate);

        return new DateDiff(calendarDays, Math.abs(calendarDays));
    }

    private Optional<HolidayApiResponse> queryHolidayApi(LocalDate date) {
        HttpRequest request =
                HttpRequest.newBuilder(holidayInfoUri(date))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();
        try {
            HttpResponse<String> response =
                    httpClient.send(
                            request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return Optional.empty();
            }

            HolidayApiResponse body =
                    objectMapper.readValue(response.body(), HolidayApiResponse.class);
            return body.code() == 0 ? Optional.of(body) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private URI holidayInfoUri(LocalDate date) {
        return URI.create(HOLIDAY_API_BASE_URL + "/" + date);
    }

    private String dayType(boolean legalHoliday, boolean adjustedWorkday, boolean weekend) {
        if (legalHoliday) {
            return "PUBLIC_HOLIDAY";
        }
        if (adjustedWorkday) {
            return "ADJUSTED_WORKDAY";
        }
        return weekend ? "WEEKEND" : "WORKDAY";
    }

    @Builder
    record DateInfo(
            String date,
            String weekday,
            String holidayName,
            String dayType,
            boolean holidayDataAvailable,
            DateDiff dateDiff) {}

    record DateDiff(long calendarDays, long absoluteCalendarDays) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HolidayApiResponse(int code, HolidayDetail holiday) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record HolidayDetail(Boolean holiday, String name) {}
}
