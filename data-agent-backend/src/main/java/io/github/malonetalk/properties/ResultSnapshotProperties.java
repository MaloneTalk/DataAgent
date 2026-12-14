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
package io.github.malonetalk.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Local, bounded analysis results. Row data never belongs in conversation metadata. */
@Data
@Validated
@Component
@ConfigurationProperties(prefix = "analysis-results")
public class ResultSnapshotProperties {
    @NotNull private Path directory = Path.of(".local", "analysis-results");

    @Min(1)
    @Max(50_000)
    private int maxRows = 10_000;

    @Min(1024)
    @Max(268_435_456)
    private long maxBytes = 64L * 1024 * 1024;

    @NotBlank private String pythonCommand = "python3";

    @Min(1)
    @Max(10_000)
    private int exportChunkRows = 100;

    @Min(1)
    @Max(1_000_000)
    private int exportMaxRows = 1_000_000;

    @Min(1024)
    @Max(4_294_967_296L)
    private long exportMaxBytes = 512L * 1024 * 1024;

    @Min(1)
    @Max(3600)
    private int exportTimeoutSeconds = 300;
}
