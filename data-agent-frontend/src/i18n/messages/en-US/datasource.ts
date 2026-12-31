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
    urlConfigured: 'Configured',
    description: 'Description:',
  },
  driverColumn: 'JDBC Driver',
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
    driverColumn: 'JDBC Driver',
    host: 'Host',
    port: 'Port',
    databaseName: 'Database Name',
    schemaName: 'Schema',
    username: 'Username',
    password: 'Password',
    connectionUrl: 'Connection URL',
    description: 'Description',
  },
  clearPassword: 'Clear the saved password',
  clearConnectionUrl: 'Clear the saved URL and use the host, port and database name',
  placeholders: {
    name: 'Please enter data source name',
    type: 'Please select connection template',
    driver: 'Please select JDBC driver',
    host: 'Please enter host address',
    port: 'Please enter port',
    databaseName: 'Please enter database name',
    schemaName: 'Enter PostgreSQL schema (optional, defaults to public)',
    username: 'Please enter username',
    password: 'Please enter password',
    keepPassword: 'Leave blank to keep the current password',
    keepUrl: 'Leave blank to keep the saved connection URL',
    connectionUrl: 'Please enter connection URL (optional)',
    connectionUrlRequired: 'Please enter connection URL (e.g. jdbc:sqlite:/path/to/db)',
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
  saveAndTest: 'Test and Save',
  driver: {
    title: 'JDBC Driver Management',
    invalid: 'Invalid',
    builtinName: '{name} (built-in)',
    add: 'Install JDBC Driver',
    upload: 'Upload Driver Package',
    uploadTipTitle: 'Upload a self-contained JDBC driver package',
    uploadTipDescription:
      'Supports .jar or .zip bundles containing the driver jar and its dependencies. Use this for custom JDBC drivers that encapsulate special authentication, without modifying backend source code or rebuilding. Configure authentication through connection URL parameters or environment variables. Uploaded drivers execute inside the backend JVM; please upload trusted jar files.',
    backToDatasource: 'Back to Data Sources',
    confirm: 'Confirm Driver Class',
    managementTipTitle:
      'Install standard JDBC drivers directly; upload a custom package for special requirements',
    runtimeExtensionDisabledTitle: 'JDBC driver runtime extension is disabled',
    runtimeExtensionDisabledDescription:
      'The application policy disables runtime JDBC driver extension. Only configured built-in drivers are available; contact an administrator to enable runtime extension if you need to install or upload drivers.',
    managementTipDescription:
      'Prefer presets or Maven coordinates for standard drivers. If a driver must encapsulate special authentication or internal logic, package it as a self-contained JDBC jar/zip and upload it without modifying backend source code or rebuilding images.',
    repositoryTip:
      'Drivers and runtime dependencies are resolved from the configured Maven repositories (Maven Central by default).',
    repositoryTipDescription:
      'Presets only fill in common coordinates. You can skip them and enter Maven coordinates directly; use Upload Driver Package for special authentication needs.',
    candidateTip:
      'This driver contains multiple JDBC implementations. Select the driver class to use.',
    chooseExistingTip:
      'Drivers for these coordinates are already installed. Select a driver class; choosing another candidate reuses downloaded artifacts and creates a new driver record.',
    installSuccess: 'JDBC driver installed',
    installFailed: 'Failed to install JDBC driver',
    alreadyInstalled: 'This JDBC driver is already installed. No need to install it again.',
    confirmPermissionRequired:
      'Confirming a candidate driver class requires JDBC driver manage permission.',
    installingTip: 'Resolving and downloading JDBC driver dependencies',
    installingDescription:
      'Keep this dialog open while the backend resolves and downloads the driver in the background.',
    noCandidates: 'No usable java.sql.Driver implementation was detected',
    deleteConfirm: 'Are you sure you want to delete JDBC driver {name}?',
    deleteDisabledBuiltin: 'Built-in drivers cannot be deleted',
    deleteDisabledInstalling: 'Cannot delete a driver while it is installing',
    deleteDisabledInUse:
      'Cannot delete this driver while {count} data source(s) are still using it',
    fields: {
      file: 'Driver File',
      preset: 'Common Drivers',
      name: 'Driver Name',
      coordinates: 'Maven Coordinates',
    },
    placeholders: {
      preset: 'Select a driver preset (optional)',
      name: 'Defaults to artifactId when empty',
      uploadName: 'Defaults to file name when empty',
      groupId: 'groupId, e.g. org.postgresql',
      artifactId: 'artifactId, e.g. postgresql',
      version: 'version, e.g. 42.7.10',
    },
    validation: {
      groupIdRequired: 'Please enter groupId',
      artifactIdRequired: 'Please enter artifactId',
      versionRequired: 'Please enter version',
      fileTypeRequired: 'Only .jar or .zip files are supported',
    },
    columns: {
      name: 'Driver Name',
      source: 'Source',
      coordinates: 'Maven Coordinates / File',
      driverClass: 'Driver Class',
      description: 'Description',
      status: 'Status',
      size: 'Disk Usage',
      usageCount: 'Datasources Using',
    },
    source: {
      BUILTIN: 'Built-in',
      MAVEN: 'Maven',
      UPLOAD: 'Uploaded',
    },
    status: {
      INSTALLING: 'Installing',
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
