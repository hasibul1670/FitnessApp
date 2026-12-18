package nodomain.freeyourgadget.gadgetbridge.devices.xiaomi;

import org.junit.Test;

import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class MiBand11CnWatchfacesTest {
    @Test
    public void managementRequiresAnInitializedMainlandBand11() {
        final GBDevice device = mock(GBDevice.class);
        when(device.getModel()).thenReturn("miwear.watch.q66cn");
        when(device.getType()).thenReturn(DeviceType.MIBAND11);
        assertFalse(MiBand11CnWatchfaces.canManage(device));

        when(device.isInitialized()).thenReturn(true);
        when(device.getState()).thenReturn(GBDevice.State.SCANNED);
        assertFalse(MiBand11CnWatchfaces.canManage(device));

        when(device.getState()).thenReturn(GBDevice.State.INITIALIZED);
        assertTrue(MiBand11CnWatchfaces.canManage(device));

        when(device.getType()).thenReturn(DeviceType.MIBAND11ACTIVE);
        assertFalse(MiBand11CnWatchfaces.canManage(device));
    }

    @Test
    public void acceptsOnlyTheKnownChinaProductIdentifiers() {
        for (String code : new String[]{"q66cn", "q66nfc", "q66tc", "q66u", "q66ys"}) {
            assertTrue(MiBand11CnWatchfaces.isCnProduct(code));
            assertTrue(MiBand11CnWatchfaces.isCnProduct("miwear.watch." + code));
        }
        for (String model : new String[]{
                null, "", "q66", "miwear.watch.q66", "miwear.watch.q66gl", "miwear.watch.q66gln",
                "miwear.watch.q66glt", "miwear.watch.q66glu", "M2616B1", "M2617B1",
                "Xiaomi Smart Band 11 3C8D", "miwear.watch.o66cn", "miwear.watch.q66cn-extra"
        }) {
            assertFalse(String.valueOf(model), MiBand11CnWatchfaces.isCnProduct(model));
        }
    }
}
