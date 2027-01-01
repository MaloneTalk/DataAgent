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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TotpUtilsTest {

    private static final String RFC_SHA1_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void base32FollowsRfc4648Vectors() {
        assertEquals("", TotpUtils.base32Encode("".getBytes(StandardCharsets.UTF_8)));
        assertEquals("MY", TotpUtils.base32Encode("f".getBytes(StandardCharsets.UTF_8)));
        assertEquals("MZXQ", TotpUtils.base32Encode("fo".getBytes(StandardCharsets.UTF_8)));
        assertEquals("MZXW6", TotpUtils.base32Encode("foo".getBytes(StandardCharsets.UTF_8)));
        assertEquals("MZXW6YQ", TotpUtils.base32Encode("foob".getBytes(StandardCharsets.UTF_8)));
        assertEquals("MZXW6YTB", TotpUtils.base32Encode("fooba".getBytes(StandardCharsets.UTF_8)));
        assertEquals(
                "MZXW6YTBOI", TotpUtils.base32Encode("foobar".getBytes(StandardCharsets.UTF_8)));

        assertArrayEquals(
                "foobar".getBytes(StandardCharsets.UTF_8),
                TotpUtils.base32Decode("MZXW6YTBOI======"));
        assertArrayEquals(
                "foobar".getBytes(StandardCharsets.UTF_8), TotpUtils.base32Decode("mzxw 6ytb oi"));
        assertThrows(IllegalArgumentException.class, () -> TotpUtils.base32Decode("MZXW1"));
    }

    @Test
    void totpMatchesRfc6238Sha1Vectors() {
        assertEquals("94287082", TotpUtils.generateCode(RFC_SHA1_SECRET, 59 / 30, 8));
        assertEquals("07081804", TotpUtils.generateCode(RFC_SHA1_SECRET, 1111111109 / 30, 8));
        assertEquals("14050471", TotpUtils.generateCode(RFC_SHA1_SECRET, 1111111111 / 30, 8));
        assertEquals("89005924", TotpUtils.generateCode(RFC_SHA1_SECRET, 1234567890 / 30, 8));
        assertEquals("69279037", TotpUtils.generateCode(RFC_SHA1_SECRET, 2000000000 / 30, 8));
        assertEquals("65353130", TotpUtils.generateCode(RFC_SHA1_SECRET, 20000000000L / 30, 8));

        assertEquals("287082", TotpUtils.generateCode(RFC_SHA1_SECRET, 59 / 30, 6));
    }

    @Test
    void verificationAcceptsAdjacentStepsAndRejectsOutsideWindow() {
        String codeAtStepOne = TotpUtils.generateCode(RFC_SHA1_SECRET, 1);
        assertEquals(1L, TotpUtils.findMatchingStep(RFC_SHA1_SECRET, codeAtStepOne, 60));
        assertNull(TotpUtils.findMatchingStep(RFC_SHA1_SECRET, codeAtStepOne, 90));
        assertNull(TotpUtils.findMatchingStep(RFC_SHA1_SECRET, "12345", 60));
        assertNull(TotpUtils.findMatchingStep(RFC_SHA1_SECRET, "abcdef", 60));
    }

    @Test
    void generatedSecretIsValidBase32AndRoundTrips() {
        String secret = TotpUtils.generateSecret();
        assertEquals(32, secret.length());
        assertTrue(secret.matches("[A-Z2-7]+"));
        assertNotNull(TotpUtils.generateCode(secret, 1));
        assertEquals(6, TotpUtils.generateCode(secret, 1).length());
        assertNotEquals(TotpUtils.generateCode(secret, 1), TotpUtils.generateCode(secret, 2));
    }

    @Test
    void invalidTimeStepIsRejected() {
        assertThrows(
                IllegalArgumentException.class, () -> TotpUtils.generateCode(RFC_SHA1_SECRET, -1));
    }
}
