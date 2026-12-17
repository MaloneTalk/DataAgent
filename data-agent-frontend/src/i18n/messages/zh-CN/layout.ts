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
    chat: 'AI 智能分析',
    modelConfig: '模型配置',
    dataSource: '数据源管理',
    semantic: '语义管理',
    domain: '数据领域',
    tableSemantic: '表语义',
    metric: '指标口径',
    relation: '逻辑外键',
    asset: '资产管理',
    report: '报告管理',
    tableExport: '表格导出',
    evidence: '数据证据',
    system: '系统管理',
    user: '用户管理',
    role: '角色管理',
  },
  routes: {
    forbidden: '暂无访问权限',
    login: '登录',
    chat: 'AI 智能分析',
    modelConfig: '模型配置',
    dataSource: '数据源管理',
    domain: '数据领域',
    tableSemantic: '表语义',
    metric: '指标口径',
    relation: '逻辑外键',
    report: '报告管理',
    tableExport: '表格导出',
    evidence: '数据证据',
    user: '用户管理',
    role: '角色管理',
    pat: 'API 访问令牌',
  },
  header: {
    switchThemeToDark: '切换到深色模式',
    switchThemeToLight: '切换到浅色模式',
    darkMode: '深色模式',
    lightMode: '浅色模式',
    tokens: '访问令牌',
    tokensTitle: 'API 访问令牌',
    version: '版本',
    versionTitle: '查看版本信息',
    frontendVersion: '前端版本',
    backendVersion: '后端版本',
    fetching: '获取中',
    github: 'GitHub',
    githubTitle: 'GitHub 仓库',
    logout: '登出',
    logoutTitle: '登出',
    language: '语言',
    languageTitle: '切换语言',
    logoutConfirmTitle: '提示',
    logoutConfirmMessage: '确定要退出登录吗？',
    logoutConfirmButton: '登出',
    cancelButton: '取消',
  },
  login: {
    subtitle: '请登录后使用',
    title: '登录',
    username: '用户名',
    password: '密码',
    usernamePlaceholder: '请输入用户名',
    passwordPlaceholder: '请输入密码',
    submit: '登录',
    submitting: '登录中...',
    usernameRequired: '请输入用户名',
    passwordRequired: '请输入密码',
    success: '登录成功',
    failed: '登录失败',
  },
  forbidden: {
    title: '暂无访问权限',
    description: '当前账号没有访问该页面的权限，请联系管理员分配权限。',
    backToHome: '返回首页',
    backToLogin: '返回登录',
  },
};

export default layout;
