/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.test;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.Band11Credentials;

/** Runs the credential store against Android Keystore using disposable synthetic credentials. */
public final class Band11KeystoreInstrumentation extends Instrumentation {
    private static final String ADDRESS = "02:00:00:00:11:99";
    private static final String FIRST_KEY = "0123456789abcdef0123456789abcdef";
    private static final String SECOND_KEY = "fedcba9876543210fedcba9876543210";

    @Override
    public void onCreate(final Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        final Bundle report = new Bundle();
        boolean passed = false;
        try {
            Band11Credentials.delete(getTargetContext(), ADDRESS);
            expect(Band11Credentials.load(getTargetContext(), ADDRESS) == null, "fixture starts empty");
            Band11Credentials.save(getTargetContext(), ADDRESS, "0X" + FIRST_KEY.toUpperCase(java.util.Locale.ROOT));
            expect(FIRST_KEY.equals(Band11Credentials.load(getTargetContext(), ADDRESS)), "normalised round trip");

            final File blob = new File(getTargetContext().getNoBackupFilesDir(), "band11/020000001199");
            final byte[] ciphertext = Files.readAllBytes(blob.toPath());
            expect(ciphertext.length == 60, "encrypted file length");
            expect(!new String(ciphertext, StandardCharsets.US_ASCII).contains(FIRST_KEY), "encrypted file contents");

            Band11Credentials.save(getTargetContext(), ADDRESS, SECOND_KEY);
            expect(SECOND_KEY.equals(Band11Credentials.load(getTargetContext(), ADDRESS)), "atomic replacement");
            ciphertext[ciphertext.length - 1] ^= 1;
            Files.write(blob.toPath(), ciphertext);
            expect(Band11Credentials.load(getTargetContext(), ADDRESS) == null, "tampered ciphertext rejected");

            Band11Credentials.delete(getTargetContext(), ADDRESS);
            expect(Band11Credentials.load(getTargetContext(), ADDRESS) == null, "credential deletion");
            report.putString("stream", "Band 11 Keystore round trip, replacement, tamper rejection and deletion passed.\n");
            passed = true;
        } catch (final Throwable failure) {
            report.putString("stream", "Band 11 Keystore test failed: " + failure.getClass().getSimpleName() + " " + failure.getMessage() + "\n");
        } finally {
            Band11Credentials.delete(getTargetContext(), ADDRESS);
        }
        finish(passed ? Activity.RESULT_OK : Activity.RESULT_CANCELED, report);
    }

    private static void expect(final boolean condition, final String step) {
        if (!condition) {
            throw new AssertionError(step);
        }
    }
}
