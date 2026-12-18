package nodomain.freeyourgadget.gadgetbridge.devices.xiaomi;

import android.util.Size;

import java.util.Locale;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType;

/** The reported regulatory model is shared across regions, so it needs an explicit CN product code. */
public final class MiBand11CnWatchfaces {
    private static final String CONFIRMED_PRODUCT = "band11_cn_confirmed_product";
    private MiBand11CnWatchfaces() {
    }

    public static boolean isCnProduct(final String model) {
        if (model == null) {
            return false;
        }
        return switch (model.toLowerCase(Locale.ROOT)) {
            case "q66cn", "q66nfc", "q66tc", "q66u", "q66ys",
                 "miwear.watch.q66cn", "miwear.watch.q66nfc", "miwear.watch.q66tc",
                 "miwear.watch.q66u", "miwear.watch.q66ys" -> true;
            default -> false;
        };
    }

    public static boolean canManage(final GBDevice device) {
        return ready(device) && (isCnProduct(device.getModel()) || (hasSharedModel(device)
                && isCnProduct(GBApplication.getDeviceSpecificSharedPrefs(device.getAddress()).getString(CONFIRMED_PRODUCT, null))));
    }

    private static boolean ready(final GBDevice device) {
        return device.getType() == DeviceType.MIBAND11 && device.isInitialized() && device.getState() != GBDevice.State.SCANNED;
    }

    public static boolean requiresProductConfirmation(final GBDevice device) {
        return ready(device) && hasSharedModel(device) && !canManage(device);
    }

    private static boolean hasSharedModel(final GBDevice device) {
        return "M2616B1".equalsIgnoreCase(device.getModel()) || "M2617B1".equalsIgnoreCase(device.getModel());
    }

    public static boolean confirmProduct(final GBDevice device, final String product) {
        if (!requiresProductConfirmation(device) || !isCnProduct(product)) {
            return false;
        }
        GBApplication.getDeviceSpecificSharedPrefs(device.getAddress()).edit()
                .putString(CONFIRMED_PRODUCT, product.toLowerCase(Locale.ROOT)).apply();
        return true;
    }

    public static boolean canInstall(final GBDevice device, final XiaomiFWHelper face) {
        if (!canManage(device) || !face.isValid() || !face.isVelaWatchface() || face.getId() == null) {
            return false;
        }
        final Size preview = face.getPreviewSize();
        final XiaomiCoordinator coordinator = (XiaomiCoordinator) device.getDeviceCoordinator();
        final Size screen = coordinator.getScreenSize();
        return preview != null && preview.getWidth() > 0 && preview.getHeight() > 0
                && screen != null && (coordinator.getWatchfacePreviewSizes().contains(preview)
                || XiaomiInstallHandler.sameAspectRatio(preview, screen));
    }
}
