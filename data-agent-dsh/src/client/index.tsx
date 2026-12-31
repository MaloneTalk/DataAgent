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

import { useCallback, useEffect, useState } from 'react';
import type { Context } from '@deepseek-ai/cordis';
import type { SettingsPathOpView } from '@deepseek-ai/dsh-api-remotes/client';
import type {} from '@deepseek-ai/dsh-client-locale/client';
import type {} from '@deepseek-ai/dsh-client-ui-plugin-manager/client';
import type {} from '@deepseek-ai/dsh-client-ui-renderer/client';
import { Button, Input } from '@deepseek-ai/dsh-client-ui-primitives/client';
import type { PropsLocale, PropsRuntime } from '@deepseek-ai/dsh-client-ui-slots/client';

const NS = 'dataAgentConfig';

type ConfigLocaleKey =
  | 'summary'
  | 'baseUrl'
  | 'baseUrlHint'
  | 'token'
  | 'tokenHint'
  | 'timeoutMs'
  | 'timeoutMsHint'
  | 'save'
  | 'saving'
  | 'saved'
  | 'saveFailed'
  | 'loading'
  | 'unavailable'
  | 'readOnly'
  | 'invalidBaseUrl'
  | 'invalidTimeout';

declare module '@deepseek-ai/dsh-client-ui-slots/client' {
  interface LocaleNamespaceMap {
    dataAgentConfig: ConfigLocaleKey;
  }
}

const zh: Record<ConfigLocaleKey, string> = {
  summary: '配置 DataAgent 服务地址和 PAT',
  baseUrl: '服务地址',
  baseUrlHint: 'DataAgent 服务根地址，例如 http://localhost:8080',
  token: '个人访问令牌（PAT）',
  tokenHint: '留空表示保持当前令牌；环境变量 DATAAGENT_TOKEN 也可提供令牌',
  timeoutMs: '请求超时（毫秒）',
  timeoutMsHint: '单次请求超时时间，最小 1000 毫秒',
  save: '保存',
  saving: '保存中…',
  saved: '已保存，插件正在重新加载配置。',
  saveFailed: '保存失败，请检查服务地址、令牌和超时配置。',
  loading: '正在读取配置…',
  unavailable: '当前无法读取该插件配置。',
  readOnly: '当前配置为只读，无法在此修改。',
  invalidBaseUrl: '请输入以 http:// 或 https:// 开头的有效服务地址。',
  invalidTimeout: '请输入不小于 1000 的数字，或留空使用默认值。',
};

const en: Record<ConfigLocaleKey, string> = {
  summary: 'Configure the DataAgent base URL and PAT',
  baseUrl: 'Server URL',
  baseUrlHint: 'DataAgent server root URL, for example http://localhost:8080',
  token: 'Personal access token (PAT)',
  tokenHint: 'Leave blank to keep the current token; DATAAGENT_TOKEN may also supply it',
  timeoutMs: 'Request timeout (ms)',
  timeoutMsHint: 'Per-request timeout in milliseconds, minimum 1000',
  save: 'Save',
  saving: 'Saving…',
  saved: 'Saved. The plugin is reloading the configuration.',
  saveFailed: 'Save failed. Check the server URL, token, and timeout.',
  loading: 'Loading configuration…',
  unavailable: 'Plugin configuration is unavailable.',
  readOnly: 'Configuration is read-only.',
  invalidBaseUrl: 'Enter an http:// or https:// server URL.',
  invalidTimeout: 'Enter a number of at least 1000, or leave blank for the default.',
};

type ConfigPageProps = PropsRuntime<'plugins.row.config'> & PropsLocale<typeof NS>;
type ConfigForm = NonNullable<ConfigPageProps['form']>;

const stackStyle = { display: 'flex', flexDirection: 'column', gap: 16 } as const;
const fieldStyle = { display: 'flex', flexDirection: 'column', gap: 6 } as const;
const hintStyle = { opacity: 0.72 } as const;
const actionsStyle = { display: 'flex', alignItems: 'center', gap: 12 } as const;

export const inject = ['slots', 'locale'];

export function apply(ctx: Context): void {
  ctx.effect(() => ctx.locale.register(NS, { zh, en }), 'data-agent: dictionaries');
  ctx.slots.inject('plugins.row.config', () =>
    ctx.slots.register(
      {
        name: 'plugins.row.config',
        key: '@malone-talk/data-agent-dsh#dataagent',
        locale: NS,
      },
      DataAgentConfigPage,
    ),
  );
}

function DataAgentConfigPage(props: ConfigPageProps) {
  if (props.view === 'summary') {
    return <>{props.t('summary')}</>;
  }
  const form = props.form;
  if (!form) {
    return <p>{props.t('unavailable')}</p>;
  }
  return <DataAgentConfigForm form={form} t={props.t} />;
}

function DataAgentConfigForm({
  form,
  t,
}: {
  readonly form: ConfigForm;
  readonly t: PropsLocale<typeof NS>['t'];
}) {
  const snapshot = form.state;
  const value = readConfigValue(snapshot.value);
  const [baseUrl, setBaseUrl] = useState(() => readString(value.baseUrl));
  const [token, setToken] = useState('');
  const [timeoutText, setTimeoutText] = useState(() => readTimeoutText(value.timeoutMs));
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<ConfigLocaleKey | null>(null);

  useEffect(() => {
    const next = readConfigValue(form.state.value);
    setBaseUrl(readString(next.baseUrl));
    setTimeoutText(readTimeoutText(next.timeoutMs));
    setToken('');
    setMessage(null);
  }, [snapshot.revision, snapshot.status]);

  const onSave = useCallback(async () => {
    const nextBaseUrl = baseUrl.trim();
    if (!isValidBaseUrl(nextBaseUrl)) {
      setMessage('invalidBaseUrl');
      return;
    }
    const nextTimeoutText = timeoutText.trim();
    const timeout = nextTimeoutText === '' ? undefined : Number(nextTimeoutText);
    if (timeout !== undefined && (!Number.isFinite(timeout) || timeout < 1000)) {
      setMessage('invalidTimeout');
      return;
    }

    const ops: SettingsPathOpView[] = [
      { op: 'set', path: ['baseUrl'], value: nextBaseUrl },
      timeout === undefined
        ? { op: 'unset', path: ['timeoutMs'] }
        : { op: 'set', path: ['timeoutMs'], value: timeout },
    ];
    if (token.trim()) {
      ops.push({ op: 'set', path: ['token'], value: token.trim() });
    }

    setSaving(true);
    setMessage(null);
    try {
      const accepted = await form.mutate(ops, form.state.revision);
      setMessage(accepted ? 'saved' : 'saveFailed');
      if (accepted) {
        setToken('');
      }
    } catch {
      setMessage('saveFailed');
    } finally {
      setSaving(false);
    }
  }, [baseUrl, token, timeoutText, form]);

  if (snapshot.status === 'loading') {
    return <p>{t('loading')}</p>;
  }
  if (snapshot.status === 'unavailable') {
    return <p>{t('unavailable')}</p>;
  }

  const disabled = !snapshot.writable || saving;
  return (
    <form
      style={stackStyle}
      onSubmit={event => {
        event.preventDefault();
        void onSave();
      }}
    >
      <label style={fieldStyle}>
        <span>{t('baseUrl')}</span>
        <Input
          value={baseUrl}
          disabled={disabled}
          onChange={event => setBaseUrl(event.target.value)}
        />
        <small style={hintStyle}>{t('baseUrlHint')}</small>
      </label>
      <label style={fieldStyle}>
        <span>{t('token')}</span>
        <Input
          type="password"
          autoComplete="off"
          value={token}
          disabled={disabled}
          onChange={event => setToken(event.target.value)}
        />
        <small style={hintStyle}>{t('tokenHint')}</small>
      </label>
      <label style={fieldStyle}>
        <span>{t('timeoutMs')}</span>
        <Input
          inputMode="numeric"
          value={timeoutText}
          disabled={disabled}
          onChange={event => setTimeoutText(event.target.value)}
        />
        <small style={hintStyle}>{t('timeoutMsHint')}</small>
      </label>
      <div style={actionsStyle}>
        <Button type="submit" variant="primary" disabled={disabled}>
          {saving ? t('saving') : t('save')}
        </Button>
        {message ? <span role="status">{t(message)}</span> : null}
      </div>
      {!snapshot.writable ? <small style={hintStyle}>{t('readOnly')}</small> : null}
    </form>
  );
}

function readConfigValue(value: unknown): Record<string, unknown> {
  return typeof value === 'object' && value !== null ? (value as Record<string, unknown>) : {};
}

function readString(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function readTimeoutText(value: unknown): string {
  return typeof value === 'number' ? String(value) : '';
}

function isValidBaseUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return url.protocol === 'http:' || url.protocol === 'https:';
  } catch {
    return false;
  }
}
