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

import type { PasskeyCredentialPayload, PasskeyOptions } from '@/api/secondFactor';

export function passkeySupported(): boolean {
  return (
    typeof window !== 'undefined' &&
    window.isSecureContext &&
    typeof window.PublicKeyCredential !== 'undefined' &&
    typeof navigator.credentials !== 'undefined'
  );
}

function base64UrlToBuffer(value: string): ArrayBuffer {
  const normalized = value.replace(/-/g, '+').replace(/_/g, '/');
  const padding = '='.repeat((4 - (normalized.length % 4)) % 4);
  const binary = atob(normalized + padding);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function bufferToBase64Url(buffer: ArrayBuffer | null | undefined): string {
  if (!buffer) return '';
  const bytes = new Uint8Array(buffer);
  let binary = '';
  bytes.forEach(byte => {
    binary += String.fromCharCode(byte);
  });
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function mapDescriptors(value: unknown): unknown {
  if (!Array.isArray(value)) return value;
  return value.map(item => {
    if (item && typeof item === 'object' && 'id' in item) {
      const descriptor = item as { id: string };
      return { ...descriptor, id: base64UrlToBuffer(descriptor.id) };
    }
    return item;
  });
}

function mapCredentialPayload(credential: PublicKeyCredential): PasskeyCredentialPayload {
  const response = credential.response as AuthenticatorAttestationResponse &
    AuthenticatorAssertionResponse;
  return {
    id: credential.id,
    rawId: bufferToBase64Url(credential.rawId),
    type: credential.type,
    clientDataJSON: bufferToBase64Url(response.clientDataJSON),
    attestationObject:
      'attestationObject' in response ? bufferToBase64Url(response.attestationObject) : undefined,
    authenticatorData:
      'authenticatorData' in response ? bufferToBase64Url(response.authenticatorData) : undefined,
    signature: 'signature' in response ? bufferToBase64Url(response.signature) : undefined,
    userHandle: 'userHandle' in response ? bufferToBase64Url(response.userHandle) : undefined,
    transports: typeof response.getTransports === 'function' ? response.getTransports() : undefined,
  };
}

export async function createPasskeyCredential(
  options: PasskeyOptions,
): Promise<PasskeyCredentialPayload> {
  const publicKey = options.publicKey as Record<string, unknown>;
  const user = publicKey.user as Record<string, unknown>;
  const creationOptions = {
    ...publicKey,
    challenge: base64UrlToBuffer(publicKey.challenge as string),
    user: { ...user, id: base64UrlToBuffer(user.id as string) },
    excludeCredentials: mapDescriptors(publicKey.excludeCredentials),
  } as unknown as PublicKeyCredentialCreationOptions;
  const credential = (await navigator.credentials.create({
    publicKey: creationOptions,
  })) as PublicKeyCredential | null;
  if (!credential) {
    throw new Error('Passkey registration was cancelled.');
  }
  return mapCredentialPayload(credential);
}

export async function getPasskeyAssertion(
  options: PasskeyOptions,
): Promise<PasskeyCredentialPayload> {
  const publicKey = options.publicKey as Record<string, unknown>;
  const requestOptions = {
    ...publicKey,
    challenge: base64UrlToBuffer(publicKey.challenge as string),
    allowCredentials: mapDescriptors(publicKey.allowCredentials),
  } as unknown as PublicKeyCredentialRequestOptions;
  const credential = (await navigator.credentials.get({
    publicKey: requestOptions,
  })) as PublicKeyCredential | null;
  if (!credential) {
    throw new Error('Passkey verification was cancelled.');
  }
  return mapCredentialPayload(credential);
}
