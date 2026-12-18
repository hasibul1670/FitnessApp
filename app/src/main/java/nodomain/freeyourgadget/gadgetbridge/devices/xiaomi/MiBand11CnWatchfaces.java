package nodomain.freeyourgadget.gadgetbridge.devices.xiaomi;

import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType;

/** Positive product identifiers only. The regulatory model and BLE name are shared across regions. */
public final class MiBand11CnWatchfaces {
    private MiBand11CnWatchfaces() {
    }

    public static boolean isCnProduct(final String model) {
        if (model == null) {
            return false;
        }
        return switch (model) {
            case "q66cn", "q66nfc", "q66tc", "q66u", "q66ys",
                 "miwear.watch.q66cn", "miwear.watch.q66nfc", "miwear.watch.q66tc",
                 "miwear.watch.q66u", "miwear.watch.q66ys" -> true;
            default -> false;
        };
    }

    public static boolean canManage(final GBDevice device) {
        return device.getType() == DeviceType.MIBAND11 && device.isInitialized()
                && device.getState() != GBDevice.State.SCANNED && isCnProduct(device.getModel());
    }
}
