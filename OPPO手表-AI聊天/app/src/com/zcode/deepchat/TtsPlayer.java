package com.zcode.deepchat;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.File;

/** 朗读回答：DeepSeek TTS 生成 WAV → MediaPlayer 播放。 */
final class TtsPlayer {
    interface Listener {
        void onStart();

        void onDone();

        void onError(int messageRes, String detail);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private DeepSeekClient client;
    private MediaPlayer player;
    private boolean playing;
    private int generation;

    boolean isPlaying() {
        return playing;
    }

    void speak(Context context, String text, String voice, Listener l) {
        stop();
        final Context app = context.getApplicationContext();
        final int gen = ++generation;
        final DeepSeekClient c = new DeepSeekClient();
        client = c;
        android.util.Log.d("DeepChat", "tts speak len=" + (text == null ? 0 : text.length())
                + " voice=" + voice + " gen=" + gen);
        final File out = new File(app.getCacheDir(),
                "tts_" + System.currentTimeMillis() + ".wav");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    c.synthesize(Settings.apiKey(app), text, voice, out);
                    if (gen != generation) {
                        out.delete();
                        return;
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen == generation) play(app, out, l, gen);
                        }
                    });
                } catch (DeepSeekClient.ApiException e) {
                    out.delete();
                    final int res = e.messageRes;
                    final String detail = e.detail;
                    if (gen == generation) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (gen == generation) l.onError(res, detail);
                            }
                        });
                    }
                } catch (Exception e) {
                    out.delete();
                    android.util.Log.w("DeepChat", "tts synth failed", e);
                    if (gen == generation) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (gen == generation) l.onError(R.string.err_tts,
                                        String.valueOf(e.getMessage()));
                            }
                        });
                    }
                }
            }
        }, "tts").start();
    }

    private void play(Context app, File file, Listener l, int gen) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(file.getAbsolutePath());
            mp.prepare();
            mp.start();
            player = mp;
            playing = true;
            l.onStart();
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer m) {
                    release();
                    file.delete();
                    l.onDone();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer m, int what, int extra) {
                    release();
                    file.delete();
                    l.onError(R.string.err_tts, "player error " + what);
                    return true;
                }
            });
        } catch (Exception e) {
            file.delete();
            release();
            l.onError(R.string.err_tts, String.valueOf(e.getMessage()));
        }
    }

    void stop() {
        generation++;
        if (client != null) client.cancel();
        client = null;
        release();
    }

    private void release() {
        playing = false;
        MediaPlayer p = player;
        player = null;
        if (p != null) {
            try {
                p.stop();
            } catch (Throwable ignored) {
            }
            try {
                p.release();
            } catch (Throwable ignored) {
            }
        }
    }

    void destroy() {
        stop();
    }
}
