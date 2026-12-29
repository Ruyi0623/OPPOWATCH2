package com.zcode.deepchat;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.RandomAccessFile;

/**
 * 16kHz / 16bit / 单声道录音，直接写 WAV。
 * 自带简易 VAD：检测到说话后，静音 1.4s 自动结束；最长 60s。
 *
 * 线程模型：录音线程只负责读/写；UI 线程 stop() 会先 join 再封口，
 * 封口动作本身加锁，避免边写边补文件头。
 */
final class VoiceRecorder {
    interface Listener {
        void onLevel(float level);

        void onAutoStop(boolean hadSpeech);
    }

    private static final int RATE = 16000;
    private static final long SILENCE_MS = 1400L;
    private static final long MAX_MS = 60000L;
    private static final long NO_SPEECH_MS = 8000L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioRecord record;
    private RandomAccessFile file;
    private File outFile;
    private Thread thread;
    private volatile boolean running;
    private boolean finished;
    private boolean hadSpeech;
    private long startedAt;
    private long totalBytes;
    private Listener listener;
    private double speechThreshold = 0.03;
    private double silenceThreshold = 0.012;

    /** 启动失败（通常是权限或麦克风被占用）返回 false。 */
    boolean start(File out, Listener l) {
        stop();
        listener = l;
        outFile = out;
        hadSpeech = false;
        totalBytes = 0;
        finished = false;
        startedAt = System.currentTimeMillis();

        int min = AudioRecord.getMinBufferSize(RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) min = 4096;
        int bufSize = Math.max(min, 1600 * 2 * 4);
        try {
            AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
            if (r.getState() != AudioRecord.STATE_INITIALIZED) {
                try {
                    r.release();
                } catch (Throwable ignored) {
                }
                return false;
            }
            RandomAccessFile f = new RandomAccessFile(out, "rw");
            f.setLength(0);
            f.write(new byte[44]);
            record = r;
            file = f;
            r.startRecording();
        } catch (Throwable t) {
            releaseRecord();
            closeFile();
            return false;
        }

        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "voice-recorder");
        thread.start();
        return true;
    }

    private void loop() {
        short[] buf = new short[1600];
        byte[] bytes = new byte[3200];
        long lastVoiceAt = System.currentTimeMillis();
        boolean auto = false;
        boolean calibrated = false;
        double noiseSum = 0;
        int noiseFrames = 0;
        int aboveFrames = 0;

        try {
            while (running) {
                AudioRecord r = record;
                RandomAccessFile f = file;
                if (r == null || f == null) break;
                int n = r.read(buf, 0, buf.length);
                if (n <= 0) continue;

                for (int i = 0; i < n; i++) {
                    short s = buf[i];
                    bytes[i * 2] = (byte) (s & 0xff);
                    bytes[i * 2 + 1] = (byte) ((s >> 8) & 0xff);
                }
                f.write(bytes, 0, n * 2);
                totalBytes += n * 2;

                double sum = 0;
                for (int i = 0; i < n; i++) {
                    double v = buf[i] / 32768.0;
                    sum += v * v;
                }
                double rms = Math.sqrt(sum / n);

                long now = System.currentTimeMillis();
                long elapsed = now - startedAt;

                // 前 400ms 当作环境噪声，动态定阈值，避免安静房间被误判成说话
                if (!calibrated) {
                    if (elapsed < 400) {
                        noiseSum += rms;
                        noiseFrames++;
                    } else {
                        double floor = noiseFrames > 0 ? noiseSum / noiseFrames : 0.006;
                        speechThreshold = Math.min(0.09,
                                Math.max(0.022, floor * 3.0));
                        silenceThreshold = Math.max(0.012, floor * 1.7);
                        calibrated = true;
                    }
                } else if (rms > speechThreshold) {
                    aboveFrames++;
                    lastVoiceAt = now;
                    if (aboveFrames >= 3) hadSpeech = true;
                } else {
                    aboveFrames = 0;
                }

                final float level = (float) Math.max(0,
                        Math.min(1, (rms - 0.003) / 0.05));
                if (listener != null) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (listener != null) listener.onLevel(level);
                        }
                    });
                }

                if (elapsed >= MAX_MS) {
                    auto = true;
                    break;
                }
                if (hadSpeech && now - lastVoiceAt >= SILENCE_MS) {
                    auto = true;
                    break;
                }
                if (!hadSpeech && elapsed >= NO_SPEECH_MS) {
                    auto = true;
                    break;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            running = false;
            finishFile();
            if (auto && listener != null) {
                final boolean speech = hadSpeech;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) listener.onAutoStop(speech);
                    }
                });
            }
        }
    }

    /** 主动停止（完成/取消）。 */
    void stop() {
        running = false;
        Thread t = thread;
        thread = null;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        finishFile();
    }

    void cancel() {
        stop();
        File f = outFile;
        if (f != null) {
            try {
                f.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    long durationMs() {
        return totalBytes * 1000L / (RATE * 2L);
    }

    boolean hasSpeech() {
        return hadSpeech;
    }

    private synchronized void finishFile() {
        if (finished) return;
        finished = true;
        releaseRecord();
        if (file != null) {
            try {
                writeWavHeader(file, (int) totalBytes);
            } catch (Throwable ignored) {
            }
            try {
                file.close();
            } catch (Throwable ignored) {
            }
            file = null;
        }
    }

    private void releaseRecord() {
        AudioRecord r = record;
        record = null;
        if (r == null) return;
        try {
            if (r.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) r.stop();
        } catch (Throwable ignored) {
        }
        try {
            r.release();
        } catch (Throwable ignored) {
        }
    }

    private void closeFile() {
        if (file != null) {
            try {
                file.close();
            } catch (Throwable ignored) {
            }
            file = null;
        }
    }

    private static void writeWavHeader(RandomAccessFile f, int dataLen) throws Exception {
        int channels = 1;
        int bits = 16;
        int byteRate = RATE * channels * bits / 8;
        int blockAlign = channels * bits / 8;

        f.seek(0);
        f.writeBytes("RIFF");
        writeLE32(f, 36 + dataLen);
        f.writeBytes("WAVE");
        f.writeBytes("fmt ");
        writeLE32(f, 16);
        writeLE16(f, 1);              // PCM
        writeLE16(f, channels);
        writeLE32(f, RATE);
        writeLE32(f, byteRate);
        writeLE16(f, blockAlign);
        writeLE16(f, bits);
        f.writeBytes("data");
        writeLE32(f, dataLen);
    }

    private static void writeLE32(RandomAccessFile f, int v) throws Exception {
        f.write(v & 0xff);
        f.write((v >> 8) & 0xff);
        f.write((v >> 16) & 0xff);
        f.write((v >> 24) & 0xff);
    }

    private static void writeLE16(RandomAccessFile f, int v) throws Exception {
        f.write(v & 0xff);
        f.write((v >> 8) & 0xff);
    }
}
