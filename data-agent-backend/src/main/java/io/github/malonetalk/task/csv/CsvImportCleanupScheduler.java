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
package io.github.malonetalk.task.csv;

import io.github.malonetalk.service.csv.CsvImportCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 仅负责定时触发，恢复和清理规则由 CSV 服务执行。 */
@Component
@RequiredArgsConstructor
public class CsvImportCleanupScheduler {
    private final CsvImportCleanupService cleanup;

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void run() {
        cleanup.cleanup();
    }
}
