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
    title: '报告管理',
    keyword: '关键字',
    sortDesc: '降序',
    sortAsc: '升序',
    search: '查询',
    export: '导出',
    exportSuccess: '导出成功',
    empty: '暂无报告数据',
    deleteConfirm: '确定要删除报告「{title}」吗？',
    columns: {
      title: '标题',
      createdAt: '创建时间',
      updatedAt: '更新时间',
    },
  },
  evidence: {
    title: '数据证据',
    search: '查询',
    statusComplete: '完整记录',
    statusPartial: '部分记录',
    queryCount: '查询次数',
    feedback: 'SQL 反馈',
    rateSql: '评价第 {position} 条 SQL',
    voteCount: '赞 {up} · 踩 {down}',
    UP: '点赞',
    DOWN: '点踩',
    NONE: '未评价',
    undo: '再次点击撤销评价',
    datasource: '数据源',
    datasourceSeparator: '、',
    empty: '暂无数据证据',
    detailTitle: '数据证据详情',
  },
  tableExport: {
    title: '结果文件',
    tabResult: '结果文件',
    tabLegacy: '历史导出',
    search: '查询',
    rowCount: '行数',
    deleteFile: '删除文件',
    deleteSuccess: '文件已删除，结果数据仍可继续使用',
    empty: '暂无文件',
    columns: {
      title: '标题',
      createdAt: '创建时间',
    },
  },
};

export default asset;
