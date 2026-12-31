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
package io.github.malonetalk.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.EncryptionProperties;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 加密核心逻辑：往返、随机性、明文拒绝、畸形密文拒绝、主密钥校验。 */
class CredentialEncryptorTest {

    private CredentialEncryptor encryption;

    @BeforeEach
    void setUp() {
        encryption = new CredentialEncryptor(propertiesWithRandomKey());
    }

    @Test
    void encryptThenDecryptReturnsOriginal() {
        String plaintext = "secret-password-123";
        String ciphertext = encryption.encrypt(plaintext);
        assertNotEquals(plaintext, ciphertext);
        assertTrue(ciphertext.startsWith("enc:v1:"));
        assertEquals(
                plaintext, encryption.decrypt(ciphertext, ErrorType.DATASOURCE_PASSWORD_INVALID));
    }

    @Test
    void samePlaintextProducesDifferentCiphertext() {
        String plaintext = "same-secret";
        assertNotEquals(encryption.encrypt(plaintext), encryption.encrypt(plaintext));
    }

    @Test
    void nullAndEmptyPassThrough() {
        assertNull(encryption.encrypt(null));
        assertEquals("", encryption.encrypt(""));
        assertNull(encryption.decrypt(null, ErrorType.DATASOURCE_PASSWORD_INVALID));
        assertEquals("", encryption.decrypt("", ErrorType.DATASOURCE_PASSWORD_INVALID));
    }

    @Test
    void plaintextIsRejected() {
        assertThrows(
                BusinessException.class,
                () ->
                        encryption.decrypt(
                                "plain-not-encrypted", ErrorType.DATASOURCE_PASSWORD_INVALID));
    }

    @Test
    void malformedCiphertextIsRejected() {
        assertThrows(
                BusinessException.class,
                () ->
                        encryption.decrypt(
                                "enc:v1:not-base64!", ErrorType.DATASOURCE_PASSWORD_INVALID));
        assertThrows(
                BusinessException.class,
                () ->
                        encryption.decrypt(
                                "enc:v2:old-format", ErrorType.DATASOURCE_PASSWORD_INVALID));
    }

    @Test
    void missingMasterKeyFailsClosed() {
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey("");
        assertThrows(IllegalStateException.class, () -> new CredentialEncryptor(props));
    }

    @Test
    void decryptingWithWrongMasterKeyFails() {
        CredentialEncryptor other = new CredentialEncryptor(propertiesWithRandomKey());
        String ciphertext = encryption.encrypt("secret");
        assertThrows(
                BusinessException.class,
                () -> other.decrypt(ciphertext, ErrorType.DATASOURCE_PASSWORD_INVALID));
    }

    private static EncryptionProperties propertiesWithRandomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey(Base64.getEncoder().encodeToString(key));
        return props;
    }
}
