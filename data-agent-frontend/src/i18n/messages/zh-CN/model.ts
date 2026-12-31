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
  title: '模型配置',
  tip: {
    title: 'API Key 仅保存在服务端，不会在列表或详情中返回',
    description:
      '模型接入地址由拥有全局模型配置权限的用户统一维护；普通用户添加私有模型时只能选择已启用的接入点，填写模型名称和 API Key。创建会话后模型不可切换。',
  },
  tabs: {
    mine: '我的模型',
    shared: '全局模型配置',
    endpoint: '模型接入点',
  },
  hint: {
    shared: '全局配置对所有用户可见，并可被用户选择用于新建会话。',
    mine: '私有配置仅自己可见；接入点由拥有全局模型配置权限的用户提供。',
    endpoint: '接入点是用户可选择的模型/API格式提供商与 baseUrl 白名单。',
  },
  endpointLabel: '{name}（{detail}）',
  providerSuffix: '（{provider}）',
  defaultAddress: '默认地址',
  useDefaultAddress: '使用默认地址',
  status: {
    enabled: '已启用',
    disabled: '已停用',
  },
  action: {
    test: '测试',
    enable: '启用',
    disable: '停用',
  },
  config: {
    createTitle: '新增模型配置',
    editTitle: '编辑模型配置',
    created: '模型配置已创建',
    updated: '模型配置已更新',
    deleted: '模型配置已删除',
    deleteConfirm: '确定要删除模型配置「{name}」吗？使用该配置的已创建会话将不再可用。',
    testNeedInput: '请先选择接入点并填写模型名称',
    clearApiKey: '清除已保存的 API Key',
    latencySuffix: '（{ms}ms）',
    apiKey: {
      configured: '已配置',
      notConfigured: '未配置',
    },
    form: {
      name: '配置名称',
      namePlaceholder: '例如 我的 DeepSeek',
      endpoint: '模型接入点',
      endpointPlaceholder: '选择管理员提供的接入点',
      modelName: '模型名称',
      modelNamePlaceholder: '例如 deepseek-chat / qwen-plus',
      apiKeyPlaceholder: '请输入 API Key',
      apiKeyKeepPlaceholder: '留空保留已保存的 API Key',
      thinking: '思考模式',
      nameRequired: '请输入配置名称',
      endpointRequired: '请选择模型接入点',
      modelNameRequired: '请输入模型名称',
      apiKeyRequired: '请输入 API Key',
    },
    testConnection: '测试连接',
    testSuccess: '连接成功',
    testFailed: '模型调用失败，请检查模型名称、接入地址和网络。',
  },
  endpoint: {
    label: '接入点',
    createTitle: '新增接入点',
    editTitle: '编辑接入点',
    created: '接入点已创建',
    updated: '接入点已更新',
    deleted: '接入点已删除',
    enabled: '接入点已启用',
    disabled: '接入点已停用',
    deleteConfirm: '确定要删除接入点「{name}」吗？被模型配置引用的接入点不能删除。',
    providerLabel: '模型/API格式提供商',
    form: {
      nameRequired: '请输入接入点名称',
      providerRequired: '请选择模型/API格式提供商',
      namePlaceholder: '例如 DeepSeek 官方',
      providerPlaceholder: '请选择模型/API格式提供商',
      baseUrlPlaceholder: '留空使用该模型/API格式提供商的默认地址',
    },
  },
};

export default messages;
