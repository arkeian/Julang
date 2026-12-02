package com.example.julang.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.util.Base64;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Utilitas foto: decode hemat memori, koreksi orientasi EXIF, kompresi untuk AI. */
public final class ImageUtils {

    private ImageUtils() {
    }

    public static Bitmap decodeSampledBitmap(Context context, Uri uri, int maxDim) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = open(context, uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim);
            Bitmap bitmap;
            try (InputStream in = open(context, uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bitmap == null) {
                return null;
            }
            int orientation = ExifInterface.ORIENTATION_NORMAL;
            try (InputStream in = open(context, uri)) {
                ExifInterface exif = new ExifInterface(in);
                orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            } catch (Exception ignored) {
            }
            return rotate(bitmap, orientation);
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap decodeSampledBitmap(Context context, File file, int maxDim) {
        return decodeSampledBitmap(context, Uri.fromFile(file), maxDim);
    }

    public static Bitmap loadDrawable(Context context, int resId, int maxDim) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(context.getResources(), resId, bounds);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim);
            Bitmap bmp = BitmapFactory.decodeResource(context.getResources(), resId, opts);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    public static int sampleSize(int width, int height, int maxDim) {
        int sample = 1;
        if (width <= 0 || height <= 0) {
            return 1;
        }
        while (width / sample > maxDim * 2 && height / sample > maxDim * 2) {
            sample *= 2;
        }
        return Math.max(1, sample);
    }

    public static Bitmap scaleDown(Bitmap source, int maxDim) {
        if (source == null) {
            return null;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        int largest = Math.max(w, h);
        if (largest <= maxDim) {
            return source;
        }
        float ratio = (float) maxDim / largest;
        int nw = Math.max(1, Math.round(w * ratio));
        int nh = Math.max(1, Math.round(h * ratio));
        return Bitmap.createScaledBitmap(source, nw, nh, true);
    }

    private static InputStream open(Context context, Uri uri) throws IOException {
        String scheme = uri.getScheme();
        if (scheme == null || "file".equalsIgnoreCase(scheme)) {
            return new FileInputStream(uri.getPath());
        }
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IOException("URI tidak bisa dibuka");
        }
        return in;
    }

    private static Bitmap rotate(Bitmap bitmap, int orientation) {
        Matrix m = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                m.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                m.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                m.postRotate(270);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                m.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                m.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                m.postRotate(90);
                m.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                m.postRotate(270);
                m.postScale(-1, 1);
                break;
            default:
                return bitmap;
        }
        Bitmap out = Bitmap.createBitmap(bitmap, 0, 0,
                bitmap.getWidth(), bitmap.getHeight(), m, true);
        if (out != bitmap) {
            bitmap.recycle();
        }
        return out;
    }

    public static String toBase64Jpeg(Bitmap bitmap, int quality) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    public static byte[] toJpegBytes(Bitmap bitmap, int quality) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
        return out.toByteArray();
    }

    public static File saveJpeg(Context context, Bitmap bitmap, String name, int quality) {
        try {
            File dir = new File(context.getCacheDir(), "captures");
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            File file = new File(dir, name + ".jpg");
            try (FileOutputStream out = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
            }
            return file;
        } catch (Exception e) {
            return null;
        }
    }
}

