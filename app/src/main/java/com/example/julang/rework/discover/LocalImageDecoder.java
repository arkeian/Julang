package com.example.julang.rework.discover;
import android.graphics.*;
import androidx.exifinterface.media.ExifInterface;
import java.io.*;

/** Bounds before decoding; strips all metadata on PNG export. All work runs off the UI thread. */
public final class LocalImageDecoder {
    private LocalImageDecoder() { }
    public static Bitmap decode(InputStream source) throws IOException {
        byte[] bytes;
        try(InputStream in=source;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>12*1024*1024)throw new IOException("Image too large");out.write(b,0,n);}bytes=out.toByteArray();
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>8192||bounds.outHeight>8192||(long)bounds.outWidth*bounds.outHeight>24000000
                ||!("image/jpeg".equals(bounds.outMimeType)||"image/png".equals(bounds.outMimeType)||"image/webp".equals(bounds.outMimeType))) throw new IOException("Unsupported image");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        options.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(bitmap==null)throw new IOException("Corrupt image");
        ExifInterface exif=new ExifInterface(new ByteArrayInputStream(bytes));int orientation=exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        Matrix m=new Matrix();switch(orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.setScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_180:m.setRotate(180);break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.setScale(1,-1);break;
            case ExifInterface.ORIENTATION_TRANSPOSE:m.setRotate(90);m.postScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_90:m.setRotate(90);break;
            case ExifInterface.ORIENTATION_TRANSVERSE:m.setRotate(-90);m.postScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_270:m.setRotate(270);break;
            default:break;
        }
        if(!m.isIdentity()){Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;}
        return bitmap;
    }
    public static byte[] png(Bitmap bitmap) throws IOException {
        Bitmap candidate=bitmap;
        try {
            while(true) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                if(!candidate.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG encoding failed");
                if(out.size()<=2*1024*1024)return out.toByteArray();
                if(Math.max(candidate.getWidth(),candidate.getHeight())<=256)throw new IOException("Encoded image too large");
                Bitmap smaller=Bitmap.createScaledBitmap(candidate,Math.max(1,candidate.getWidth()*3/4),Math.max(1,candidate.getHeight()*3/4),true);
                if(candidate!=bitmap)candidate.recycle();
                candidate=smaller;
            }
        } finally {if(candidate!=bitmap)candidate.recycle();}
    }
}
