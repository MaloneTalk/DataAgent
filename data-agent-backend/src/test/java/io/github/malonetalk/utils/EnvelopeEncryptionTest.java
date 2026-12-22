/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

import io.github.malonetalk.properties.EncryptionProperties;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 信封加密核心逻辑：往返、随机性、幂等、畸形密文拒绝、主密钥校验。 */
class EnvelopeEncryptionTest {

    private EnvelopeEncryption encryption;

    @BeforeEach
    void setUp() {
        encryption = new EnvelopeEncryption(propertiesWithRandomKey());
    }

    @Test
    void encryptThenDecryptReturnsOriginal() {
        String plaintext = "secret-password-123";
        String ciphertext = encryption.encrypt(plaintext);
        assertNotEquals(plaintext, ciphertext);
        assertTrue(ciphertext.startsWith("enc:v1:"));
        assertEquals(plaintext, encryption.decrypt(ciphertext));
    }

    @Test
    void samePlaintextProducesDifferentCiphertext() {
        String plaintext = "same-secret";
        assertNotEquals(encryption.encrypt(plaintext), encryption.encrypt(plaintext));
    }

    @Test
    void decryptIsIdempotentForPlaintext() {
        assertEquals("plain-not-encrypted", encryption.decrypt("plain-not-encrypted"));
        assertNull(encryption.decrypt(null));
    }

    @Test
    void malformedCiphertextIsRejected() {
        assertThrows(IllegalStateException.class, () -> encryption.decrypt("enc:v1:only-one-part"));
        assertThrows(IllegalStateException.class, () -> encryption.decrypt("enc:v1:a.b.c.d"));
    }

    @Test
    void missingMasterKeyFailsClosed() {
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey("");
        assertThrows(IllegalStateException.class, () -> new EnvelopeEncryption(props));
    }

    @Test
    void decryptingWithWrongMasterKeyFails() {
        EnvelopeEncryption other = new EnvelopeEncryption(propertiesWithRandomKey());
        String ciphertext = encryption.encrypt("secret");
        assertThrows(IllegalStateException.class, () -> other.decrypt(ciphertext));
    }

    private static EncryptionProperties propertiesWithRandomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey(Base64.getEncoder().encodeToString(key));
        return props;
    }
}
