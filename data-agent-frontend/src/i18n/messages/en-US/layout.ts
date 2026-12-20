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

const layout = {
  brand: 'Data Agent',
  menu: {
    chat: 'AI Analysis',
    modelConfig: 'Model Config',
    dataSource: 'Data Sources',
    semantic: 'Semantics',
    domain: 'Domains',
    tableSemantic: 'Table Semantics',
    metric: 'Metrics',
    relation: 'Logical Foreign Keys',
    asset: 'Assets',
    report: 'Reports',
    tableExport: 'Table Exports',
    evidence: 'Data Evidence',
    system: 'System',
    user: 'Users',
    role: 'Roles',
    inviteCode: 'Invite Codes',
  },
  routes: {
    forbidden: 'Access Denied',
    login: 'Sign In',
    register: 'Register',
    chat: 'AI Analysis',
    modelConfig: 'Model Config',
    dataSource: 'Data Sources',
    domain: 'Domains',
    tableSemantic: 'Table Semantics',
    metric: 'Metrics',
    relation: 'Logical Foreign Keys',
    report: 'Reports',
    tableExport: 'Table Exports',
    evidence: 'Data Evidence',
    user: 'Users',
    role: 'Roles',
    inviteCode: 'Invite Codes',
    pat: 'PAT',
  },
  header: {
    switchThemeToDark: 'Switch to dark mode',
    switchThemeToLight: 'Switch to light mode',
    darkMode: 'Dark',
    lightMode: 'Light',
    tokens: 'PAT',
    tokensTitle: 'Personal access tokens (PAT)',
    version: 'Version',
    versionTitle: 'View version information',
    frontendVersion: 'Frontend version',
    backendVersion: 'Backend version',
    fetching: 'Fetching...',
    github: 'GitHub',
    githubTitle: 'GitHub repository',
    logout: 'Sign Out',
    logoutTitle: 'Sign out',
    language: 'Language',
    languageTitle: 'Switch language',
    logoutConfirmTitle: 'Confirm',
    logoutConfirmMessage: 'Are you sure you want to sign out?',
    logoutConfirmButton: 'Sign Out',
    cancelButton: 'Cancel',
  },
  login: {
    subtitle: 'Please sign in to continue',
    title: 'Sign In',
    username: 'Username',
    password: 'Password',
    usernamePlaceholder: 'Enter your username',
    passwordPlaceholder: 'Enter your password',
    submit: 'Sign In',
    submitting: 'Signing in...',
    usernameRequired: 'Please enter your username',
    passwordRequired: 'Please enter your password',
    success: 'Signed in',
    failed: 'Sign in failed',
    registerLink: 'Register with an invite code',
  },
  register: {
    subtitle: 'Create an account with an invite code',
    inviteCode: 'Invite Code',
    inviteCodePlaceholder: 'Enter invite code',
    username: 'Username',
    usernamePlaceholder: 'Enter username',
    displayName: 'Display Name',
    displayNamePlaceholder: 'Enter display name',
    password: 'Password',
    passwordPlaceholder: 'At least 6 characters',
    confirmPassword: 'Confirm Password',
    confirmPasswordPlaceholder: 'Re-enter password',
    submit: 'Register',
    submitting: 'Registering...',
    success: 'Registered. Please sign in.',
    backToLogin: 'Back to Sign In',
    inviteCodeRequired: 'Please enter invite code',
    usernameRequired: 'Please enter username',
    displayNameRequired: 'Please enter display name',
    passwordRequired: 'Please enter password',
    passwordLength: 'Password must be at least 6 characters',
    confirmPasswordRequired: 'Please confirm password',
    passwordMismatch: 'Passwords do not match',
  },
  forbidden: {
    title: 'Access Denied',
    description:
      'Your account does not have permission to access this page. Contact an administrator to request access.',
    backToHome: 'Back to Home',
    backToLogin: 'Back to Sign In',
  },
};

export default layout;
