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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */

import type { ThirdPartyAuthProviderRequest } from '@/api/thirdPartyAuth';

export type ThirdPartyAuthForm = ThirdPartyAuthProviderRequest;

export interface ThirdPartyAuthTemplate {
  key: 'github' | 'feishu' | 'dingtalk' | 'wecom' | 'custom';
  labelKey: string;
  fields: Partial<ThirdPartyAuthForm>;
}

export const defaultProviderForm: ThirdPartyAuthForm = {
  code: '',
  displayName: '',
  iconUrl: '',
  authorizationUri: '',
  tokenUri: '',
  userInfoUri: '',
  clientId: '',
  clientSecret: '',
  adapter: 'STANDARD_OAUTH2',
  scopes: '',
  tokenRequestFormat: 'FORM',
  tokenAuthMethod: 'CLIENT_SECRET_POST',
  tokenClientIdParam: 'client_id',
  tokenClientSecretParam: 'client_secret',
  tokenGrantTypeParam: 'grant_type',
  tokenRedirectUriParam: 'redirect_uri',
  tokenAccessTokenField: 'access_token',
  userInfoTokenHeader: 'Authorization',
  userInfoTokenPrefix: 'Bearer',
  subjectFields: '',
  displayNameFields: '',
  description: '',
};

export const thirdPartyAuthTemplates: ThirdPartyAuthTemplate[] = [
  // https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps
  {
    key: 'github',
    labelKey: 'system.thirdPartyAuth.templates.github',
    fields: {
      code: 'github',
      iconUrl: '/oauth-icons/github.svg',
      authorizationUri: 'https://github.com/login/oauth/authorize',
      tokenUri: 'https://github.com/login/oauth/access_token',
      userInfoUri: 'https://api.github.com/user',
      scopes: 'read:user',
      tokenRequestFormat: 'FORM',
      tokenAuthMethod: 'CLIENT_SECRET_POST',
      tokenClientIdParam: 'client_id',
      tokenClientSecretParam: 'client_secret',
      tokenGrantTypeParam: 'grant_type',
      tokenRedirectUriParam: 'redirect_uri',
      tokenAccessTokenField: 'access_token',
      userInfoTokenHeader: 'Authorization',
      userInfoTokenPrefix: 'Bearer',
      subjectFields: 'id',
      displayNameFields: 'name,login',
    },
  },
  // https://open.feishu.cn/document/common-capabilities/sso/api/obtain-oauth-code
  // https://open.feishu.cn/document/uAjLw4CM/ukTMukTMukTM/authentication-management/access-token/get-user-access-token-v3
  // https://open.feishu.cn/document/uAjLw4CM/ukTMukTMukTM/reference/authen-v1/user_info/get
  {
    key: 'feishu',
    labelKey: 'system.thirdPartyAuth.templates.feishu',
    fields: {
      code: 'feishu',
      iconUrl: '/oauth-icons/feishu.svg',
      authorizationUri: 'https://accounts.feishu.cn/open-apis/authen/v1/authorize',
      tokenUri: 'https://accounts.feishu.cn/oauth/v3/token',
      userInfoUri: 'https://open.feishu.cn/open-apis/authen/v1/user_info',
      scopes: '',
      tokenRequestFormat: 'FORM',
      tokenAuthMethod: 'CLIENT_SECRET_POST',
      tokenClientIdParam: 'client_id',
      tokenClientSecretParam: 'client_secret',
      tokenGrantTypeParam: 'grant_type',
      tokenRedirectUriParam: 'redirect_uri',
      tokenAccessTokenField: 'access_token',
      userInfoTokenHeader: 'Authorization',
      userInfoTokenPrefix: 'Bearer',
      subjectFields: 'data.union_id,data.open_id',
      displayNameFields: 'data.name',
    },
  },
  // https://open.dingtalk.com/document/orgapp-server/tutorial-obtaining-user-personal-information
  // https://open.dingtalk.com/document/development/obtain-user-token
  // https://open.dingtalk.com/document/development/dingtalk-retrieve-user-information
  {
    key: 'dingtalk',
    labelKey: 'system.thirdPartyAuth.templates.dingtalk',
    fields: {
      code: 'dingtalk',
      iconUrl: '/oauth-icons/dingtalk.svg',
      authorizationUri: 'https://login.dingtalk.com/oauth2/auth?prompt=consent',
      tokenUri: 'https://api.dingtalk.com/v1.0/oauth2/userAccessToken',
      userInfoUri: 'https://api.dingtalk.com/v1.0/contact/users/me',
      scopes: 'openid',
      tokenRequestFormat: 'JSON',
      tokenAuthMethod: 'CLIENT_SECRET_POST',
      tokenClientIdParam: 'clientId',
      tokenClientSecretParam: 'clientSecret',
      tokenGrantTypeParam: 'grantType',
      tokenRedirectUriParam: '',
      tokenAccessTokenField: 'accessToken',
      userInfoTokenHeader: 'x-acs-dingtalk-access-token',
      userInfoTokenPrefix: '',
      subjectFields: 'unionId,openId',
      displayNameFields: 'nick',
    },
  },
  // https://developer.work.weixin.qq.com/document/path/98152
  // https://developer.work.weixin.qq.com/document/path/91039
  // https://developer.work.weixin.qq.com/document/path/98176
  {
    key: 'wecom',
    labelKey: 'system.thirdPartyAuth.templates.wecom',
    fields: {
      code: 'wecom',
      iconUrl: '/oauth-icons/wecom.svg',
      adapter: 'WECOM',
      authorizationUri: 'https://login.work.weixin.qq.com/wwlogin/sso/login?agentid=',
      tokenUri: 'https://qyapi.weixin.qq.com/cgi-bin/gettoken',
      userInfoUri: 'https://qyapi.weixin.qq.com/cgi-bin/auth/getuserinfo',
      scopes: '',
      tokenRequestFormat: 'FORM',
      tokenAuthMethod: 'CLIENT_SECRET_POST',
      tokenClientIdParam: 'client_id',
      tokenClientSecretParam: 'client_secret',
      tokenGrantTypeParam: 'grant_type',
      tokenRedirectUriParam: '',
      tokenAccessTokenField: 'access_token',
      userInfoTokenHeader: 'Authorization',
      userInfoTokenPrefix: 'Bearer',
      subjectFields: 'userid,openid',
      displayNameFields: 'userid',
    },
  },
  {
    key: 'custom',
    labelKey: 'system.thirdPartyAuth.templates.custom',
    fields: {},
  },
];
