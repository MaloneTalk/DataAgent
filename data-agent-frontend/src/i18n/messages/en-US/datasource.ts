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
  title: 'Data Source Management',
  csvSpace: 'CSV Workspace',
  addDatasource: 'Add Data Source',
  deleteConfirm: 'Are you sure you want to delete data source: {name}?',
  activateSuccess: 'Activated',
  deactivateSuccess: 'Disabled',
  status: {
    active: 'Active',
    disabled: 'Disabled',
  },
  test: {
    untested: 'Not tested',
    success: 'Connection succeeded',
    failed: 'Connection failed. Check the host, port, database name, credentials, and network.',
  },
  csvMysqlLabel: 'CSV (MySQL)',
  expand: {
    port: 'Port:',
    databaseName: 'Database:',
    username: 'Username:',
    connectionUrl: 'Connection URL:',
    description: 'Description:',
  },
  host: 'Host',
  statusColumn: 'Active Status',
  lastTestResult: 'Last Test Result',
  actions: {
    testConnection: 'Test Connection',
    viewTables: 'View Tables',
    activate: 'Activate',
    deactivate: 'Disable',
  },
  tableSemantics: 'Table Semantics',
  loadFailed: 'Failed to load data, ',
  clickRetry: 'click to retry',
  editSuccess: 'Data source updated',
  createSuccess: 'Connection test passed, data source saved',
  fields: {
    name: 'Data Source Name',
    type: 'Connection Template',
    driver: 'JDBC Driver',
    host: 'Host',
    port: 'Port',
    databaseName: 'Database Name',
    username: 'Username',
    password: 'Password',
    connectionUrl: 'Connection URL',
    description: 'Description',
  },
  placeholders: {
    name: 'Please enter data source name',
    type: 'Please select connection template',
    driver: 'Please select JDBC driver',
    host: 'Please enter host address',
    port: 'Please enter port',
    databaseName: 'Please enter database name',
    username: 'Please enter username',
    password: 'Please enter password',
    connectionUrl: 'Please enter connection URL (optional)',
    description: 'Please enter description',
  },
  validation: {
    nameRequired: 'Please enter data source name',
    typeRequired: 'Please select connection template',
    driverRequired: 'Please select JDBC driver',
    hostRequired: 'Please enter host address',
    portRequired: 'Please enter port',
    databaseNameRequired: 'Please enter database name',
    usernameRequired: 'Please enter username',
    connectionUrlRequired: 'Please enter connection URL (e.g. jdbc:sqlite:/path/to/db)',
  },
  editTitle: 'Edit Data Source',
  createTitle: 'Add Data Source',
  driverTipTitle: 'Only the MySQL driver is built in by default',
  driverTipDescription:
    'Before using PostgreSQL / Oracle or other databases, add the corresponding JDBC driver dependency to data-agent-backend/pom.xml and rebuild the backend. Otherwise the connection will report "Database driver not found".',
  sqliteTipTitle: 'SQLite is a local file database',
  sqliteTipDescription:
    'No need to fill in host / port / database name. Enter the file path directly in "Connection URL", e.g. jdbc:sqlite:/path/to/db.',
  saveAndTest: 'Test and Save',
  driver: {
    title: 'JDBC Driver Management',
    add: 'Install JDBC Driver',
    backToDatasource: 'Back to Data Sources',
    confirm: 'Confirm Driver Class',
    repositoryTip:
      'Drivers and their runtime dependencies are resolved and downloaded from the configured Maven repositories (Maven Central by default).',
    candidateTip:
      'This driver contains multiple JDBC implementations. Select the driver class to use.',
    installSuccess: 'JDBC driver installed',
    deleteConfirm: 'Are you sure you want to delete JDBC driver {name}?',
    fields: {
      coordinates: 'Maven Coordinates',
    },
    placeholders: {
      coordinates: 'e.g. org.postgresql:postgresql:42.7.10',
    },
    validation: {
      coordinatesRequired: 'Enter Maven coordinates in groupId:artifactId:version format',
    },
    columns: {
      name: 'Driver Name',
      coordinates: 'Maven Coordinates',
      driverClass: 'Driver Class',
      status: 'Status',
      artifacts: 'Artifacts',
    },
    status: {
      PENDING_CONFIRM: 'Driver class required',
      READY: 'Ready',
      FAILED: 'Failed',
    },
  },
  csv: {
    status: {
      PREVIEWED: 'Pending confirmation',
      QUEUED: 'Queued',
      IMPORTING: 'Importing',
      DATA_READY: 'Syncing semantics',
      SYNCING: 'Syncing semantics',
      CLEANING: 'Cleaning up',
      CLEANUP_FAILED: 'Cleanup failed',
      READY: 'Ready',
      IMPORT_FAILED: 'Import failed',
      SYNC_FAILED: 'Semantic sync failed',
      DELETING: 'Deleting',
      DELETE_FAILED: 'Delete failed',
      EXPIRED: 'File expired',
    },
    deleteConfirm: 'This will delete "{name}" and its imported data. This cannot be undone.',
    deleteTitle: 'Delete CSV',
    deleted: 'Deleted',
    alert:
      'Each CSV file is imported as a table. After completion, you can add semantics and configure table access permissions in role authorization.',
    import: 'Import CSV',
    manageSemantics: 'Manage Table Semantics',
    columns: {
      displayName: 'Table Name',
      originalFilename: 'Original File',
      records: 'Records',
      errorMessage: 'Error Message',
    },
    adjustAndImport: 'Adjust and Import',
    retrySync: 'Retry Sync',
  },
  csvUpload: {
    selectFileFirst: 'Please select a CSV file first',
    fileTooLarge: 'File size cannot exceed 50 MiB',
    fillNames: 'Please fill in the table name and all column names',
    submitted: 'Import submitted. You can check progress in the records.',
    alert:
      'A single file can contain up to 50 MiB, 100,000 records, and 100 columns. Please confirm the column types; a conversion failure stops the entire import.',
    csvFile: 'CSV File',
    chooseFileAria: 'Choose CSV file',
    encoding: 'Encoding',
    delimiter: 'Delimiter',
    delimiterComma: 'Comma',
    delimiterSemicolon: 'Semicolon',
    delimiterTab: 'Tab',
    parseOptions: 'Parse Options',
    header: 'First record is header',
    emptyAsNull: 'Convert empty cells to NULL',
    repreview: 'Preview Again',
    uploadPreview: 'Upload and Preview',
    optionsChanged:
      'Parse options changed. Please preview again before submitting. Previewing again resets column types.',
    displayName: 'Table Name',
    description: 'Description',
    inferHint:
      'Types are inferred from the first 1,000 records. Use text for IDs with leading zeros; use DECIMAL for amounts.',
    columnName: 'Column Name',
    lengthPrecision: 'Length / Precision',
    precisionAria: 'Total digits',
    scaleAria: 'Decimal places',
    previewHint: 'Data Preview (up to 20 rows)',
    confirmImport: 'Confirm Import',
  },
  tables: {
    title: 'Tables in {name}',
    loadFailed:
      'Failed to load tables. Please check the data source connection and database permissions.',
    reload: 'Reload',
    count: '{count} tables or views in total',
    empty: 'No visible tables or views in the current database',
    view: 'View',
    table: 'Table',
  },
};

export default messages;
