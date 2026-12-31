/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

const asset = {
  report: {
    title: 'Report Management',
    keyword: 'Keyword',
    sortDesc: 'Descending',
    sortAsc: 'Ascending',
    search: 'Search',
    export: 'Export',
    exportSuccess: 'Exported',
    empty: 'No report data',
    deleteConfirm: 'Are you sure you want to delete report "{title}"?',
    columns: {
      title: 'Title',
      createdAt: 'Created at',
      updatedAt: 'Updated at',
    },
  },
  evidence: {
    title: 'Data Evidence',
    search: 'Search',
    statusComplete: 'Complete record',
    statusPartial: 'Partial record',
    queryCount: 'Query count',
    feedback: 'SQL feedback',
    rateSql: 'Rate SQL query {position}',
    voteCount: 'Likes {up} · Dislikes {down}',
    UP: 'Like',
    DOWN: 'Dislike',
    NONE: 'Not rated',
    undo: 'Click again to remove your rating',
    datasource: 'Data source',
    datasourceSeparator: ', ',
    empty: 'No data evidence',
    detailTitle: 'Data Evidence Details',
  },
  tableExport: {
    title: 'Result Files',
    tabResult: 'Result files',
    tabLegacy: 'Legacy exports',
    search: 'Search',
    rowCount: 'Rows',
    deleteFile: 'Delete file',
    deleteSuccess: 'File deleted. Result data remains available.',
    empty: 'No files',
    columns: {
      title: 'Title',
      createdAt: 'Created at',
    },
  },
};

export default asset;
