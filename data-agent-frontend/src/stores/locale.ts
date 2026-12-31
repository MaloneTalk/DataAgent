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

import { ref, watch } from 'vue';
import { defineStore } from 'pinia';
import i18n, { setI18nLocale } from '@/i18n';
import { normalizeLocale, type AppLocale } from '@/i18n/locales';

const STORAGE_KEY = 'dataagent-locale';

function loadStoredLocale(): AppLocale {
  try {
    const stored = normalizeLocale(globalThis.localStorage.getItem(STORAGE_KEY));
    if (stored) return stored;
  } catch {
    // ignore
  }
  const languages = globalThis.navigator?.languages?.length
    ? globalThis.navigator.languages
    : [globalThis.navigator?.language];
  for (const language of languages) {
    const normalized = normalizeLocale(language);
    if (normalized) return normalized;
  }
  return 'zh-CN';
}

function applyLocale(locale: AppLocale) {
  setI18nLocale(locale);
  globalThis.document?.documentElement.setAttribute('lang', locale);
  try {
    globalThis.localStorage.setItem(STORAGE_KEY, locale);
  } catch {
    // ignore
  }
}

export const useLocaleStore = defineStore('locale', () => {
  const locale = ref<AppLocale>(loadStoredLocale());

  applyLocale(locale.value);

  watch(locale, value => {
    applyLocale(value);
  });

  function setLocale(next: AppLocale) {
    locale.value = next;
  }

  return { locale, setLocale };
});

export function getI18nLocale(): AppLocale {
  return i18n.global.locale.value as AppLocale;
}
