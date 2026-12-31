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
  title: 'Model Configuration',
  tip: {
    title: 'API keys are stored only on the server and are never returned in lists or details',
    description:
      'Model endpoints are maintained centrally by users with global model configuration permission. Regular users adding a private model can only select an enabled endpoint and enter the model name and API key. The model cannot be switched after a session is created.',
  },
  tabs: {
    mine: 'My Models',
    shared: 'Global Model Configuration',
    endpoint: 'Model Endpoints',
  },
  hint: {
    shared: 'Global configurations are visible to all users and can be selected for new sessions.',
    mine: 'Private configurations are visible only to you; endpoints are provided by users with global model configuration permission.',
    endpoint:
      'An endpoint defines the model/API format provider and base URL whitelist available to users.',
  },
  endpointLabel: '{name} ({detail})',
  providerSuffix: ' ({provider})',
  defaultAddress: 'Default address',
  useDefaultAddress: 'Use default address',
  status: {
    enabled: 'Enabled',
    disabled: 'Disabled',
  },
  action: {
    test: 'Test',
    enable: 'Enable',
    disable: 'Disable',
  },
  config: {
    createTitle: 'Add Model Configuration',
    editTitle: 'Edit Model Configuration',
    created: 'Model configuration created',
    updated: 'Model configuration updated',
    deleted: 'Model configuration deleted',
    deleteConfirm:
      'Delete model configuration "{name}"? Existing sessions using this configuration will no longer be available.',
    testNeedInput: 'Please select an endpoint and enter a model name first',
    clearApiKey: 'Clear the saved API Key',
    latencySuffix: ' ({ms}ms)',
    apiKey: {
      configured: 'Configured',
      notConfigured: 'Not configured',
    },
    form: {
      name: 'Configuration Name',
      namePlaceholder: 'e.g. My DeepSeek',
      endpoint: 'Model Endpoint',
      endpointPlaceholder: 'Select an endpoint provided by an administrator',
      modelName: 'Model Name',
      modelNamePlaceholder: 'e.g. deepseek-chat / qwen-plus',
      apiKeyPlaceholder: 'Please enter API Key',
      apiKeyKeepPlaceholder: 'Leave blank to keep the saved API Key',
      thinking: 'Thinking Mode',
      nameRequired: 'Please enter a configuration name',
      endpointRequired: 'Please select a model endpoint',
      modelNameRequired: 'Please enter a model name',
      apiKeyRequired: 'Please enter API Key',
    },
    testConnection: 'Test Connection',
    testSuccess: 'Connection succeeded',
    testFailed: 'Model request failed. Check the model name, endpoint URL, and network.',
  },
  endpoint: {
    label: 'Endpoint',
    createTitle: 'Add Endpoint',
    editTitle: 'Edit Endpoint',
    created: 'Endpoint created',
    updated: 'Endpoint updated',
    deleted: 'Endpoint deleted',
    enabled: 'Endpoint enabled',
    disabled: 'Endpoint disabled',
    deleteConfirm:
      'Delete endpoint "{name}"? Endpoints referenced by model configurations cannot be deleted.',
    providerLabel: 'Model/API Format Provider',
    form: {
      nameRequired: 'Please enter an endpoint name',
      providerRequired: 'Please select a model/API format provider',
      namePlaceholder: 'e.g. DeepSeek Official',
      providerPlaceholder: 'Please select a model/API format provider',
      baseUrlPlaceholder: "Leave blank to use the provider's default address",
    },
  },
};

export default messages;
