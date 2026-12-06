package cn.grow.personal;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import java.util.Random;

/**
 * Pure offline procedural ambient white-noise synthesizer (0 KB assets, zero network/permissions).
 * Supports 6 calm soundscapes: rain, tick, ocean, stream, woodfish, chime.
 */
public class AmbientAudio {
    static final String[][] SOUNDS = {
        {"rain", "雨声 · 清润", "自然音"},
        {"fire", "篝火噼啪", "暖夜音"},
        {"ocean", "夏日海滩", "自然音"},
        {"stream", "小河流水", "自然音"},
        {"night", "夏夜虫鸣", "静谧音"},
        {"tick", "时钟滴答", "节律音"},
        {"woodfish", "静心木鱼", "氛围音"},
        {"chime", "清风风铃", "轻音乐"}
    };

    private static volatile boolean running = false;
    private static volatile String currentKey = "rain";
    private static volatile float gain = 0.45f;
    private static Thread worker = null;

    static synchronized boolean isPlaying() { return running; }
    static synchronized String getSoundKey() { return currentKey; }
    static float getGain() { return gain; }
    static void setGain(float v) { gain = Math.max(0.05f, Math.min(0.95f, v)); }
    static String labelOf(String key) {
        for (String[] s : SOUNDS) if (s[0].equals(key)) return s[1];
        return "雨声 · 清润";
    }

    static synchronized void setSound(String key) {
        if (key != null && !key.isEmpty()) currentKey = key;
    }

    static synchronized void start(String key) {
        if (key != null && !key.isEmpty()) currentKey = key;
        if (running && worker != null && worker.isAlive()) return;
        running = true;
        worker = new Thread(AmbientAudio::loop, "GrowAmbientAudio");
        worker.setDaemon(true);
        worker.start();
    }

    static synchronized void stop() {
        running = false;
        Thread t = worker;
        worker = null;
        if (t != null) {
            try { t.interrupt(); } catch (Throwable ignored) {}
        }
    }

    /** Plays a gentle 1.8s offline synthesized singing-bowl chime when focus or rest completes. */
    static void playCompletionBell() {
        Thread bell = new Thread(() -> {
            final int sr = 22050;
            final int totalSamples = (int) (sr * 1.8);
            AudioTrack track = null;
            try {
                short[] pcm = new short[totalSamples];
                for (int i = 0; i < totalSamples; i++) {
                    double t = (double) i / sr;
                    double att = Math.min(1.0, t / 0.018);
                    double env1 = Math.exp(-t * 2.2);
                    double env2 = Math.exp(-Math.max(0.0, t - 0.22) * 2.6);
                    double note1 = (Math.sin(2.0 * Math.PI * 528.0 * t) * 0.65 + Math.sin(2.0 * Math.PI * 1056.0 * t) * 0.20) * env1;
                    double note2 = t >= 0.22
                        ? (Math.sin(2.0 * Math.PI * 792.0 * (t - 0.22)) * 0.55 + Math.sin(2.0 * Math.PI * 1584.0 * (t - 0.22)) * 0.15) * env2
                        : 0.0;
                    double v = Math.max(-0.95, Math.min(0.95, (note1 + note2) * att * 0.48));
                    pcm[i] = (short) (v * 32767.0);
                }
                track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                    .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                    .setBufferSizeInBytes(pcm.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
                track.write(pcm, 0, pcm.length);
                track.play();
                Thread.sleep(1900);
            } catch (Throwable ignored) {
            } finally {
                if (track != null) {
                    try { track.stop(); } catch (Throwable ignored) {}
                    try { track.release(); } catch (Throwable ignored) {}
                }
            }
        }, "GrowCompletionBell");
        bell.setDaemon(true);
        bell.start();
    }

    private static void loop() {
        final int sr = 22050;
        AudioTrack track = null;
        try {
            int minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int bufBytes = Math.max(minBuf * 2, 4096);
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
                .setAudioFormat(new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build())
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
            track.play();

            short[] pcm = new short[1024];
            Random rng = new Random();
            double b0 = 0, b1 = 0, b2 = 0, lp = 0, bp = 0;
            long sampleIdx = 0;
            double chimePhase = 0, chimeFreq = 523.25, chimeEnv = 0;
            double[] pentatonic = {523.25, 587.33, 659.25, 783.99, 880.00, 1046.50};

            while (running && !Thread.currentThread().isInterrupted()) {
                String mode = currentKey;
                for (int i = 0; i < pcm.length; i++, sampleIdx++) {
                    double t = (double) sampleIdx / sr;
                    double white = rng.nextDouble() * 2.0 - 1.0;
                    double out = 0.0;

                    if ("rain".equals(mode)) {
                        // Warm pink noise + gentle droplet shimmer
                        b0 = 0.997 * b0 + white * 0.029;
                        b1 = 0.985 * b1 + white * 0.032;
                        b2 = 0.950 * b2 + white * 0.048;
                        double pink = b0 + b1 + b2 + white * 0.02;
                        double drop = (rng.nextInt(9000) == 0) ? (rng.nextDouble() * 0.35) : 0.0;
                        lp = 0.72 * lp + 0.28 * (pink + drop);
                        out = lp * 1.15;
                    } else if ("fire".equals(mode)) {
                        // Warm hearth rumble + soft wooden crackles
                        b0 = 0.994 * b0 + white * 0.042;
                        lp = 0.88 * lp + 0.12 * b0;
                        if (chimeEnv < 0.003 && rng.nextInt(950) == 0) {
                            chimeEnv = 0.28 + rng.nextDouble() * 0.45;
                        }
                        double crackle = white * chimeEnv;
                        chimeEnv *= 0.965;
                        out = lp * 1.45 + crackle * 0.65;
                    } else if ("night".equals(mode)) {
                        // Quiet warm night breeze + rhythmic cricket pulse (4.2 kHz AM)
                        b0 = 0.996 * b0 + white * 0.018;
                        double chirpGate = Math.sin(2.0 * Math.PI * 2.2 * t) > 0.15 ? 1.0 : 0.0;
                        double pulse = 0.5 + 0.5 * Math.sin(2.0 * Math.PI * 28.0 * t);
                        double carrier = Math.sin(2.0 * Math.PI * 4180.0 * t);
                        out = b0 * 0.65 + carrier * pulse * chirpGate * 0.085;
                    } else if ("tick".equals(mode)) {
                        // Crisp 1Hz mechanical escapement tick-tock
                        int posInSec = (int) (sampleIdx % sr);
                        boolean evenSec = ((sampleIdx / sr) % 2) == 0;
                        if (posInSec < 950) {
                            double dt = (double) posInSec / sr;
                            double env = Math.exp(-dt * 115.0);
                            double freq = evenSec ? 1680.0 : 1320.0;
                            out = Math.sin(2.0 * Math.PI * freq * dt) * env * 0.75 + white * env * 0.22;
                        } else {
                            out = white * 0.004; // subtle room air
                        }
                    } else if ("ocean".equals(mode)) {
                        // Slow breathing wave swell (0.11 Hz)
                        b0 = 0.996 * b0 + white * 0.032;
                        b1 = 0.975 * b1 + white * 0.045;
                        double swell = 0.28 + 0.72 * Math.pow(0.5 + 0.5 * Math.sin(2.0 * Math.PI * 0.11 * t), 1.8);
                        lp = 0.86 * lp + 0.14 * (b0 + b1);
                        out = lp * swell * 1.65;
                    } else if ("stream".equals(mode)) {
                        // Babbling brook: modulated band-pass noise
                        b0 = 0.99 * b0 + white * 0.05;
                        lp = 0.78 * lp + 0.22 * white;
                        bp = 0.92 * bp + 0.08 * (lp - b0);
                        double ripple = 0.65 + 0.35 * Math.sin(2.0 * Math.PI * 0.38 * t + 0.8 * Math.sin(2.0 * Math.PI * 0.17 * t));
                        out = (bp * 2.2 + b0 * 0.45) * ripple;
                    } else if ("woodfish".equals(mode)) {
                        // Calm zen wooden temple block every 1.5s
                        int period = (int) (sr * 1.5);
                        int pos = (int) (sampleIdx % period);
                        if (pos < 7000) {
                            double dt = (double) pos / sr;
                            double env = Math.exp(-dt * 16.5);
                            double body = Math.sin(2.0 * Math.PI * 428.0 * dt) * 0.65
                                + Math.sin(2.0 * Math.PI * 862.0 * dt) * Math.exp(-dt * 32.0) * 0.28;
                            out = body * env * 0.95;
                        } else {
                            out = white * 0.003;
                        }
                    } else { // chime
                        // Gentle breeze + occasional pentatonic wind chime
                        b0 = 0.996 * b0 + white * 0.022;
                        if (chimeEnv < 0.002 && rng.nextInt(sr * 2) == 0) {
                            chimeFreq = pentatonic[rng.nextInt(pentatonic.length)];
                            chimeEnv = 0.42;
                            chimePhase = 0;
                        }
                        double tone = 0.0;
                        if (chimeEnv > 0.001) {
                            chimePhase += 2.0 * Math.PI * chimeFreq / sr;
                            tone = (Math.sin(chimePhase) * 0.75 + Math.sin(chimePhase * 2.0) * 0.25) * chimeEnv;
                            chimeEnv *= 0.99982;
                        }
                        out = b0 * 0.55 + tone;
                    }

                    double scaled = Math.max(-0.98, Math.min(0.98, out * gain));
                    pcm[i] = (short) (scaled * 32767.0);
                }
                if (running) track.write(pcm, 0, pcm.length);
            }
        } catch (Throwable ignored) {
        } finally {
            if (track != null) {
                try { track.stop(); } catch (Throwable ignored) {}
                try { track.release(); } catch (Throwable ignored) {}
            }
            running = false;
        }
    }
}
