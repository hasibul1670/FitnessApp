/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class Band11CredentialsTest {
    @Test
    public void acceptsOnlyFullLengthHexKeys() {
        final String fixture = "0123456789abcdef0123456789abcdef";
        assertTrue(Band11Credentials.isValid(fixture));
        assertTrue(Band11Credentials.isValid(" 0X0123456789ABCDEF0123456789ABCDEF "));
        assertFalse(Band11Credentials.isValid(""));
        assertFalse(Band11Credentials.isValid(fixture.substring(1)));
        assertFalse(Band11Credentials.isValid(fixture + "0"));
        assertFalse(Band11Credentials.isValid(fixture.substring(1) + "z"));
        assertFalse(Band11Credentials.isValid("0x0x" + fixture));
    }
}
