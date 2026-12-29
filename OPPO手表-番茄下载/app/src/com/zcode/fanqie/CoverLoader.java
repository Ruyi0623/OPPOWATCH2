package com.zcode.fanqie;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;

import java.io.ByteArrayInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 封面异步加载（小尺寸采样，失败静默）。 */
final class CoverLoader {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final android.util.LruCache<String, Bitmap> CACHE =
            new android.util.LruCache<String, Bitmap>(24) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount() / 1024;
                }
            };

    private CoverLoader() {}

    static void load(final ImageView view, final String url) {
        if (url == null || url.isEmpty()) return;
        view.setTag(url);
        Bitmap hit = CACHE.get(url);
        if (hit != null) {
            view.setImageBitmap(hit);
            return;
        }
        POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] data = Http.getBytes(url);
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(new ByteArrayInputStream(data), null, o);
                    int sample = 1;
                    while (o.outWidth / sample > 160 || o.outHeight / sample > 220) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o2);
                    if (bmp == null) return;
                    CACHE.put(url, bmp);
                    view.post(new Runnable() {
                        @Override
                        public void run() {
                            if (url.equals(view.getTag())) view.setImageBitmap(bmp);
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }
}
