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

import common from './common';
import layout from './layout';
import errors from './errors';
import chat from './chat';
import datasource from './datasource';
import semantic from './semantic';
import metric from './metric';
import model from './model';
import asset from './asset';
import system from './system';
import type { MessageSchema } from '../zh-CN';

const enUS: MessageSchema = {
  common,
  layout,
  errors,
  chat,
  datasource,
  semantic,
  metric,
  model,
  asset,
  system,
};

export default enUS;
