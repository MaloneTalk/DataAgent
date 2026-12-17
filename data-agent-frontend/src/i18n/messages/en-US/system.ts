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
  user: {
    title: 'User Management',
    create: 'New User',
    edit: 'Edit User',
    editProfile: 'Edit Profile',
    assignRole: 'Assign Role',
    assignRoleTitle: 'Assign Role - {username}',
    resetPassword: 'Reset Password',
    username: 'Username',
    displayName: 'Display Name',
    role: 'Role',
    superAdmin: 'Super Admin',
    unassigned: 'Unassigned',
    toggleConfirm: 'Are you sure you want to {action} user "{name}"?',
    actionConfirm: 'Confirm Action',
    toggleSuccess: '{action} succeeded',
    assignSuccess: 'Role assigned',
    profileSaved: 'Profile saved',
    created: 'Created',
    rolePlaceholder: 'Please select a role',
    usernamePlaceholder: 'Please enter username',
    displayNamePlaceholder: 'Please enter display name',
    password: 'Password',
    passwordPlaceholder: '6-64 characters',
    passwordLength: 'Length 6-64',
    passwordRequired: 'Please enter password',
    usernameRequired: 'Please enter username',
    displayNameRequired: 'Please enter display name',
    saveProfile: 'Save Profile',
    createUser: 'Create User',
    newPassword: 'New Password',
    confirmPassword: 'Confirm Password',
    newPasswordRequired: 'Please enter new password',
    confirmPasswordRequired: 'Please confirm new password',
    confirmPasswordPlaceholder: 'Re-enter new password',
    passwordMismatch: 'Passwords do not match',
    resetTitle: 'Reset Password - {username}',
    passwordResetSuccess: 'Password reset',
  },
  role: {
    title: 'Role Management',
    create: 'New Role',
    edit: 'Edit Role',
    name: 'Role Name',
    namePlaceholder: 'Please enter role name',
    nameRequired: 'Please enter role name',
    copy: 'Copy',
    copyName: '{name} Copy',
    copySuccess: 'Copied',
    copyFrom: 'Copy From',
    noCopy: 'Do not copy (create blank role)',
    capabilities: 'Capabilities',
    dataScope: 'Data Scope',
    changeLog: 'Change Log',
    deleteConfirm: 'Are you sure you want to delete role "{name}"?',
    created: 'Created',
    updated: 'Updated',
    deleted: 'Deleted',
  },
  capabilities: {
    title: 'Role Capabilities',
    description:
      'Unchecked capabilities are denied by default. Only grant management is restricted to super admins; other capabilities can be assigned as needed.',
    presets: 'Common presets:',
    presetTitle: '{description}; click again to unapply',
    clear: 'Clear Selected',
    selectAll: 'Select All Assignable',
    selectAllConfirm:
      'This will select all assignable capabilities, giving the role near-admin privileges. Continue?',
    selectAllTitle: 'Select All Capabilities',
    superAdminOnly: ' (Super admin only)',
    saved: 'Capabilities saved',
  },
  capabilityLog: {
    title: 'Capability Change Log - {roleName}',
    time: 'Operation Time',
    operator: 'Operator',
    fallbackOperator: 'User {id}',
    changes: 'Permission Changes',
    added: 'Added',
    removed: 'Removed',
  },
  dataScope: {
    title: 'Table/View & Column Permissions — {roleName}',
    datasource: 'Datasource',
    datasourcePlaceholder: 'Select datasource',
    emptyTables: 'No synced tables or views in this datasource',
    view: 'View',
    table: 'Table',
    hiddenColumns:
      'Hidden columns (checked columns are hidden; new columns are visible by default):',
    noColumns: 'No column information for this table',
    save: 'Save Permissions',
    selectDatasource: 'Please select a datasource first',
    saved: 'Permissions saved',
  },
  pat: {
    title: 'API Access Tokens',
    create: 'New Token',
    createTitle: 'New Access Token',
    createdTitle: 'Token Created',
    name: 'Name',
    namePlaceholder: 'e.g. macbook-cli / cursor',
    nameRequired: 'Please enter token name',
    expiry: 'Expiration',
    expiryRequired: 'Please select expiration',
    expiryDays: '{days} days',
    expiresAt: 'Expires At',
    tokenPrefix: 'Token Prefix',
    lastUsed: 'Last Used',
    revoke: 'Revoke',
    revokeConfirm: 'Are you sure you want to revoke token "{name}"?',
    revokeSuccess: 'Revoked',
    copied: 'Copied to clipboard',
    copyFailed: 'Copy failed, please select and copy manually',
    tipTitle: 'The token is shown only once at creation',
    tipDescription:
      'Copy and save it immediately after creation. If lost, you can only revoke it and create a new one. Each user can keep up to 10 active tokens.',
    statusValid: 'Active',
    statusExpired: 'Expired',
    statusRevoked: 'Revoked',
    createdTipTitle: 'Copy and save it immediately',
    createdTipDescription:
      'You will not be able to view this Token again after closing this window.',
    copyToken: 'Copy Token',
    saved: 'I have saved it',
    nameLabel: 'Name: ',
    expiresAtLabel: 'Expires At: ',
    loadFailed: 'Failed to load data, ',
    clickRetry: 'click to retry',
  },
};

export default messages;
