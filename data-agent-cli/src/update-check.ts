/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { dirname } from 'node:path';
import { updateCacheFilePath } from './config/store.js';
import { VERSION } from './version.js';

const NPM_LATEST_URL = 'https://registry.npmjs.org/@malone-talk%2Fdata-agent-cli/latest';
const CACHE_TTL_MS = 24 * 60 * 60 * 1000;
const FETCH_TIMEOUT_MS = 1500;

interface UpdateCache {
  latestVersion: string;
  checkedAt: string;
}

interface ParsedVersion {
  major: number;
  minor: number;
  patch: number;
  prerelease: string[];
}

export function shouldCheckUpdate(argv: string[]): boolean {
  if (process.env.DATAAGENT_NO_UPDATE_CHECK?.trim()) {
    return false;
  }
  if (
    argv.includes('--help') ||
    argv.includes('-h') ||
    argv.includes('--version') ||
    argv.includes('-v')
  ) {
    return false;
  }
  const command = argv[2];
  return command !== 'skill-template' && command !== 'check-update';
}

export interface CliUpdateInfo {
  currentVersion: string;
  latestVersion?: string;
  updateAvailable: boolean;
}

export async function getUpdateInfo(options: { force?: boolean } = {}): Promise<CliUpdateInfo> {
  const latest = await resolveLatestVersion(Boolean(options.force));
  return {
    currentVersion: VERSION,
    latestVersion: latest,
    updateAvailable: Boolean(latest) && compareVersions(latest ?? '', VERSION) > 0,
  };
}

export async function checkForUpdate(): Promise<string | null> {
  const info = await getUpdateInfo();
  if (!info.updateAvailable || !info.latestVersion) {
    return null;
  }
  return (
    `A newer data-agent-cli is available: ${info.latestVersion} (current ${info.currentVersion}). ` +
    'Update with: npm install -g @malone-talk/data-agent-cli@latest'
  );
}

/** 服务端兼容性只比较正式版本号，预发布后缀按正式版本处理。 */
export function meetsServerMinimum(current: string, minimum: string): boolean {
  const a = parseVersion(current);
  const b = parseVersion(minimum);
  if (!a || !b) {
    return false;
  }
  for (const key of ['major', 'minor', 'patch'] as const) {
    if (a[key] !== b[key]) {
      return a[key] > b[key];
    }
  }
  return true;
}

async function resolveLatestVersion(force = false): Promise<string | undefined> {
  const cached = await readCache();
  if (!force && cached && isFresh(cached)) {
    return cached.latestVersion;
  }
  const latest = await fetchLatestVersion();
  if (latest) {
    await writeCache({ latestVersion: latest, checkedAt: new Date().toISOString() });
    return latest;
  }
  return cached?.latestVersion;
}

function isFresh(cache: UpdateCache): boolean {
  const checkedAt = Date.parse(cache.checkedAt);
  return Number.isFinite(checkedAt) && Date.now() - checkedAt < CACHE_TTL_MS;
}

async function fetchLatestVersion(): Promise<string | undefined> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), FETCH_TIMEOUT_MS);
  try {
    const response = await fetch(NPM_LATEST_URL, {
      headers: {
        Accept: 'application/json',
        'User-Agent': `data-agent-cli/${VERSION}`,
      },
      signal: controller.signal,
    });
    if (!response.ok) {
      return undefined;
    }
    const parsed = (await response.json()) as { version?: unknown };
    return typeof parsed.version === 'string' && parseVersion(parsed.version)
      ? parsed.version
      : undefined;
  } catch {
    return undefined;
  } finally {
    clearTimeout(timer);
  }
}

async function readCache(): Promise<UpdateCache | undefined> {
  try {
    const parsed = JSON.parse(await readFile(updateCacheFilePath(), 'utf8')) as unknown;
    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
      return undefined;
    }
    const value = parsed as Record<string, unknown>;
    if (
      typeof value.latestVersion !== 'string' ||
      !parseVersion(value.latestVersion) ||
      typeof value.checkedAt !== 'string'
    ) {
      return undefined;
    }
    return { latestVersion: value.latestVersion, checkedAt: value.checkedAt };
  } catch {
    return undefined;
  }
}

async function writeCache(cache: UpdateCache): Promise<void> {
  try {
    const path = updateCacheFilePath();
    await mkdir(dirname(path), { recursive: true, mode: 0o700 });
    await writeFile(path, `${JSON.stringify(cache, null, 2)}\n`, { mode: 0o600 });
  } catch {
    // 更新检查缓存写入失败不能影响 CLI 命令。
  }
}

function parseVersion(value: string): ParsedVersion | undefined {
  const match = /^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$/.exec(
    value.trim(),
  );
  if (!match) {
    return undefined;
  }
  const major = Number(match[1]);
  const minor = Number(match[2]);
  const patch = Number(match[3]);
  if (![major, minor, patch].every(Number.isSafeInteger)) {
    return undefined;
  }
  return {
    major,
    minor,
    patch,
    prerelease: match[4] ? match[4].split('.') : [],
  };
}

function compareVersions(left: string, right: string): number {
  const a = parseVersion(left);
  const b = parseVersion(right);
  if (!a || !b) {
    return 0;
  }
  for (const key of ['major', 'minor', 'patch'] as const) {
    if (a[key] !== b[key]) {
      return a[key] - b[key];
    }
  }
  if (a.prerelease.length === 0 && b.prerelease.length === 0) {
    return 0;
  }
  if (a.prerelease.length === 0) {
    return 1;
  }
  if (b.prerelease.length === 0) {
    return -1;
  }
  const length = Math.max(a.prerelease.length, b.prerelease.length);
  for (let index = 0; index < length; index += 1) {
    const leftPart = a.prerelease[index];
    const rightPart = b.prerelease[index];
    if (leftPart === undefined) {
      return -1;
    }
    if (rightPart === undefined) {
      return 1;
    }
    if (leftPart === rightPart) {
      continue;
    }
    const leftNumeric = /^\d+$/.test(leftPart);
    const rightNumeric = /^\d+$/.test(rightPart);
    if (leftNumeric && rightNumeric) {
      return Number(leftPart) - Number(rightPart);
    }
    if (leftNumeric !== rightNumeric) {
      return leftNumeric ? -1 : 1;
    }
    return leftPart < rightPart ? -1 : 1;
  }
  return 0;
}
