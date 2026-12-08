package com.example.julang.rework.discover;

import android.graphics.Bitmap;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import static org.junit.Assert.*;

/** Real Android decoder/export probes; requires an authorized device. */
@RunWith(AndroidJUnit4.class)
public final class LocalImageDecoderTest {
    @Test public void pngExportRoundTripsToBoundedBitmap() throws Exception {
        Bitmap original=Bitmap.createBitmap(1600,800,Bitmap.Config.ARGB_8888);
        original.eraseColor(0xff009353);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        assertTrue(original.compress(Bitmap.CompressFormat.PNG,100,bytes));
        Bitmap decoded=LocalImageDecoder.decode(new ByteArrayInputStream(bytes.toByteArray()));
        assertTrue(decoded.getWidth()<=1024);
        assertTrue(decoded.getHeight()<=1024);
        byte[] png=LocalImageDecoder.png(decoded);
        assertEquals(137,png[0]&255);
        assertTrue(png.length<=2*1024*1024);
        original.recycle();decoded.recycle();
    }
    @Test public void corruptAndOversizedInputsFailBeforePixelAllocation() {
        assertThrows(IOException.class,()->LocalImageDecoder.decode(new ByteArrayInputStream(new byte[]{1,2,3})));
        assertThrows(IOException.class,()->LocalImageDecoder.decode(new ByteArrayInputStream(new byte[12*1024*1024+1])));
    }
}
