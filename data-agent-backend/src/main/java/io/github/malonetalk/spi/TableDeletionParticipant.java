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
package io.github.malonetalk.spi;

/**
 * Domain checks and cleanup join the caller's datasource lock and transaction. Implementations
 * must not start independent transactions: a rejection or cleanup failure aborts the whole phase.
 */
public interface TableDeletionParticipant {
    /** Read-only veto, called for every participant before the task enters DELETING. */
    default void requireUnreferenced(Integer datasourceId, String tableName) {}

    /** Runs after physical cleanup; Spring ordering keeps grants ahead of semantic deletion. */
    default void removeMetadata(Integer datasourceId, String tableName) {}
}
