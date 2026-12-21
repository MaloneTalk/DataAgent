/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

const messages = {
  title: '数据源管理',
  csvSpace: 'CSV 分析空间',
  addDatasource: '新增数据源',
  deleteConfirm: '确定要删除数据源: {name} 吗？',
  activateSuccess: '激活成功',
  deactivateSuccess: '禁用成功',
  status: {
    active: '已激活',
    disabled: '已禁用',
  },
  test: {
    untested: '未测试',
    success: '连接成功',
    failed: '连接失败，请检查地址、端口、数据库名、账号密码及网络',
  },
  csvMysqlLabel: 'CSV（MySQL）',
  expand: {
    port: '端口：',
    databaseName: '数据库名：',
    username: '用户名：',
    connectionUrl: '连接URL：',
    description: '描述：',
  },
  host: '主机地址',
  statusColumn: '激活状态',
  lastTestResult: '最近测试结果',
  actions: {
    testConnection: '测试连接',
    viewTables: '查看表',
    activate: '激活',
    deactivate: '禁用',
  },
  tableSemantics: '表语义',
  loadFailed: '数据加载失败，',
  clickRetry: '点击重试',
  editSuccess: '编辑成功',
  createSuccess: '连接测试通过，数据源已保存',
  fields: {
    name: '数据源名称',
    type: '连接模板',
    driver: 'JDBC 驱动',
    host: '主机地址',
    port: '端口',
    databaseName: '数据库名',
    username: '用户名',
    password: '密码',
    connectionUrl: '连接URL',
    description: '描述',
  },
  placeholders: {
    name: '请输入数据源名称',
    type: '请选择连接模板',
    driver: '请选择 JDBC 驱动',
    host: '请输入主机地址',
    port: '请输入端口',
    databaseName: '请输入数据库名',
    username: '请输入用户名',
    password: '请输入密码',
    connectionUrl: '请输入连接URL（可选）',
    description: '请输入描述',
  },
  validation: {
    nameRequired: '请输入数据源名称',
    typeRequired: '请选择连接模板',
    driverRequired: '请选择 JDBC 驱动',
    hostRequired: '请输入主机地址',
    portRequired: '请输入端口',
    databaseNameRequired: '请输入数据库名',
    usernameRequired: '请输入用户名',
    connectionUrlRequired: '请输入连接URL（如 jdbc:sqlite:/path/to/db）',
  },
  editTitle: '编辑数据源',
  createTitle: '新增数据源',
  driverTipTitle: '后端默认仅内置 MySQL 驱动',
  driverTipDescription:
    '使用 PostgreSQL / Oracle 等其他数据库前，请先在 data-agent-backend/pom.xml 中添加对应 JDBC 驱动依赖并重新构建后端，否则连接时会提示「未找到数据库驱动」。',
  sqliteTipTitle: 'SQLite 为本地文件数据库',
  sqliteTipDescription:
    '无需填写主机 / 端口 / 数据库名，请在「连接URL」中直接填写形如 jdbc:sqlite:/path/to/db 的文件路径。',
  saveAndTest: '测试并保存',
  driver: {
    title: 'JDBC 驱动管理',
    add: '安装 JDBC 驱动',
    backToDatasource: '返回数据源',
    confirm: '确认驱动类',
    repositoryTip: '驱动将从后端配置的 Maven 仓库（默认 Maven Central）解析并下载完整运行时依赖。',
    candidateTip: '该驱动包含多个 JDBC 实现类，请选择用于连接的数据源驱动类。',
    installSuccess: 'JDBC 驱动安装成功',
    deleteConfirm: '确定要删除 JDBC 驱动 {name} 吗？',
    fields: {
      coordinates: 'Maven 坐标',
    },
    placeholders: {
      coordinates: '例如 org.postgresql:postgresql:42.7.10',
    },
    validation: {
      coordinatesRequired: '请输入 groupId:artifactId:version 格式的 Maven 坐标',
    },
    columns: {
      name: '驱动名称',
      coordinates: 'Maven 坐标',
      driverClass: '驱动类',
      status: '状态',
      artifacts: '依赖数',
    },
    status: {
      PENDING_CONFIRM: '待确认驱动类',
      READY: '可用',
      FAILED: '失败',
    },
  },
  csv: {
    status: {
      PREVIEWED: '待确认',
      QUEUED: '排队中',
      IMPORTING: '导入中',
      DATA_READY: '同步语义中',
      SYNCING: '同步语义中',
      CLEANING: '清理中',
      CLEANUP_FAILED: '清理失败',
      READY: '已就绪',
      IMPORT_FAILED: '导入失败',
      SYNC_FAILED: '语义同步失败',
      DELETING: '删除中',
      DELETE_FAILED: '删除失败',
      EXPIRED: '文件已过期',
    },
    deleteConfirm: '将删除「{name}」及其导入数据，无法恢复。',
    deleteTitle: '删除 CSV',
    deleted: '已删除',
    alert: '每个 CSV 文件导入为一张表。完成后可补充语义，并在角色授权中配置表的访问权限。',
    import: '导入 CSV',
    manageSemantics: '管理表语义',
    columns: {
      displayName: '表名称',
      originalFilename: '原文件',
      records: '记录数',
      errorMessage: '错误说明',
    },
    adjustAndImport: '调整并导入',
    retrySync: '重试同步',
  },
  csvUpload: {
    selectFileFirst: '请先选择 CSV 文件',
    fileTooLarge: '文件不能超过 50 MiB',
    fillNames: '请填写表名称及所有字段名称',
    submitted: '已提交导入，可在记录中查看进度',
    alert: '单文件最多 50 MiB、10 万条记录、100 列。请确认字段类型，转换失败会停止整次导入。',
    csvFile: 'CSV 文件',
    chooseFileAria: '选择 CSV 文件',
    encoding: '编码',
    delimiter: '分隔符',
    delimiterComma: '逗号',
    delimiterSemicolon: '分号',
    delimiterTab: 'Tab',
    parseOptions: '解析选项',
    header: '第一条记录是表头',
    emptyAsNull: '空单元格转为 NULL',
    repreview: '重新预览',
    uploadPreview: '上传并预览',
    optionsChanged: '解析选项已变化，请重新预览后提交。重新预览会重置字段类型。',
    displayName: '表名称',
    description: '说明',
    inferHint: '根据前 1,000 条数据推断类型。编号有前导零时请使用文本；金额请使用 DECIMAL。',
    columnName: '字段名称',
    lengthPrecision: '长度 / 精度',
    precisionAria: '总位数',
    scaleAria: '小数位数',
    previewHint: '数据预览（最多 20 条）',
    confirmImport: '确认导入',
  },
  tables: {
    title: '{name} 的表',
    loadFailed: '读取表列表失败，请检查数据源连接和数据库权限',
    reload: '重新加载',
    count: '共 {count} 个表或视图',
    empty: '当前数据库没有可见的表或视图',
    view: '视图',
    table: '表',
  },
};

export default messages;
