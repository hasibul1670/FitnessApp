/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.activity;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Date;

import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.XiaomiPreferences;
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.XiaomiSupport;
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.services.XiaomiHealthService;
import nodomain.freeyourgadget.gadgetbridge.util.CheckSums;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = android.app.Application.class)
public class XiaomiActivityAcknowledgementTest {
    private final XiaomiHealthService service = mock(XiaomiHealthService.class);
    private final GBDevice device = mock(GBDevice.class);
    private final XiaomiActivityParser parser = mock(XiaomiActivityParser.class);
    private final XiaomiActivityFileId id = new XiaomiActivityFileId(new Date(1735689600000L), 0, 0, 0, 0, 1);
    private XiaomiActivityFileFetcher fetcher;

    @Before
    public void setUp() {
        final XiaomiSupport support = mock(XiaomiSupport.class);
        when(service.getSupport()).thenReturn(support);
        when(support.getDevice()).thenReturn(device);
        when(support.getContext()).thenReturn(mock(Context.class));
        fetcher = new XiaomiActivityFileFetcher(service) {
            @Override
            protected void dumpBytesToExternalStorage(final XiaomiActivityFileId fileId, final byte[] bytes) {
                // Each test supplies a synthetic file and a controlled persistence result.
            }
        };
    }

    @Test
    public void acknowledgesAfterSuccessfulPersistence() {
        try (MockedStatic<XiaomiActivityParser> parsers = mockStatic(XiaomiActivityParser.class);
             MockedStatic<XiaomiPreferences> prefs = mockStatic(XiaomiPreferences.class)) {
            parsers.when(() -> XiaomiActivityParser.create(any())).thenReturn(parser);
            prefs.when(() -> XiaomiPreferences.keepActivityDataOnDevice(device)).thenReturn(false);
            when(parser.parse(any(), any(), any(), any())).thenReturn(true);

            fetcher.addChunk(singleChunk());

            final InOrder order = inOrder(parser, service);
            order.verify(parser).parse(any(), any(), any(), any());
            order.verify(service).ackRecordedData(argThat(file -> file.compareTo(id) == 0));
        }
    }

    @Test
    public void retainsFilesWhenPersistenceFails() {
        try (MockedStatic<XiaomiActivityParser> parsers = mockStatic(XiaomiActivityParser.class)) {
            parsers.when(() -> XiaomiActivityParser.create(any())).thenReturn(parser);
            when(parser.parse(any(), any(), any(), any())).thenThrow(new IllegalStateException("Synthetic persistence failure"));

            fetcher.addChunk(singleChunk());

            verify(parser).parse(any(), any(), any(), any());
            verify(service, never()).ackRecordedData(any());
        }
    }

    @Test
    public void rejectsCorruptDataBeforeAcknowledgement() {
        final byte[] corrupt = singleChunk();
        corrupt[corrupt.length - 1] ^= 1;

        fetcher.addChunk(corrupt);

        verify(service, never()).ackRecordedData(any());
    }

    private byte[] singleChunk() {
        final ByteBuffer file = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
        file.put(id.toBytes());
        file.putInt(16, CheckSums.getCRC32(file.array(), 0, 16));
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) 1).putShort((short) 1).put(file.array()).array();
    }
}
