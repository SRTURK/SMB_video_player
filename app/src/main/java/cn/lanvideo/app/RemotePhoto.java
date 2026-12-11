package cn.lanvideo.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;

import java.io.*;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import jcifs.CIFSContext;
import jcifs.smb.SmbFile;
import jcifs.smb.SmbFileInputStream;

final class RemotePhoto {
    static boolean supports(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        switch (name.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "jpg": case "jpeg": case "png": case "webp": case "bmp": case "gif": return true;
            default: return false;
        }
    }

    static Bitmap read(String url, CIFSContext context, File cache, int edge, BooleanSupplier valid) throws IOException {
        File temp = File.createTempFile("photo-", ".tmp", cache);
        try {
            try (SmbFile file = new SmbFile(Uri.decode(url), context);
                 InputStream in = new SmbFileInputStream(file);
                 OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[65536];
                long remaining = file.length();
                while (remaining > 0 && valid.getAsBoolean()) {
                    int count = in.read(buffer, 0, (int)Math.min(buffer.length, remaining));
                    if (count <= 0) throw new EOFException();
                    out.write(buffer, 0, count);
                    remaining -= count;
                }
            }
            if (!valid.getAsBoolean()) throw new InterruptedIOException();
            if (Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(temp), (decoder, info, source) -> {
                    int width = info.getSize().getWidth(), height = info.getSize().getHeight();
                    double scale = Math.min(1d, (double)edge / Math.max(width, height));
                    decoder.setTargetSize(Math.max(1,(int)(width*scale)), Math.max(1,(int)(height*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(temp.getPath(), options);
            options.inSampleSize = 1;
            while (Math.max(options.outWidth,options.outHeight) / options.inSampleSize > edge) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap image = BitmapFactory.decodeFile(temp.getPath(), options);
            if (image == null) throw new IOException("图片格式无法解码");
            return image;
        } finally {
            temp.delete();
        }
    }
}
