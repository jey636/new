package cn.grow.personal;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import java.util.Random;

/** Built-in focus sounds, curated online streams, and the offline soundscape renderer. */
public class AmbientAudio {
    static final String DEFAULT_KEY = "waltz";
    static final String CREDITS = "Bossa Antigua, Clear Air, Dream Culture, Deliberate Thought, Carefree, Nightdreams\nKevin MacLeod (incompetech.com)\nLicensed under Creative Commons Attribution 4.0\nhttps://creativecommons.org/licenses/by/4.0/\nOriginal audio, unchanged.\n\nChopin Waltz & Prelude — craftonautJP (CC0)\nhttps://github.com/craftonautJP/imperfect-piano-performances";
    static final String KEY_LOCAL = "local";
    static final String[][] SOUNDS = {
        {DEFAULT_KEY, "圆舞曲", "阅读 · 钢琴", "2:44"},
        {"prelude", "前奏曲", "复习 · 钢琴", "1:19"},
        {"bossa_antigua", "海风波萨", "整理 · 爵士", "4:43"},
        {"clear_air", "晴空微风", "写作 · 清新", "3:04"},
        {"dream_culture", "梦境", "深读 · 氛围", "3:34"},
        {"deliberate_thought", "慢思考", "编程 · 电子", "2:57"},
        {"carefree", "轻快午后", "家务 · 弹拨", "3:25"},
        {"nightdreams", "夜梦", "放松 · 冥想", "6:36"},
        {"rain", "雨声 · 清润", "自然音"},
        {"fire", "篝火噼啪", "暖夜音"},
        {"ocean", "夏日海滩", "自然音"},
        {"stream", "小河流水", "自然音"},
        {"night", "夏夜虫鸣", "静谧音"},
        {"tick", "时钟滴答", "节律音"},
        {"woodfish", "静心木鱼", "氛围音"},
        {"chime", "清风风铃", "环境音"}
    };

    static final int[] RECORDINGS = {
        R.raw.chopin_waltz, R.raw.chopin_prelude, R.raw.bossa_antigua,
        R.raw.clear_air,
        R.raw.dream_culture,
        R.raw.deliberate_thought,
        R.raw.carefree,
        R.raw.nightdreams
    };

    /** Verified HTTPS royalty-free focus tracks (Kevin MacLeod / Incompetech, CC-BY 4.0). */
    static final String[][] ONLINE_TRACKS = {
        {"net_gymnopedie", "萨蒂 · 裸体歌舞", "古典钢琴", "3:07", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Gymnopedie%20No%201.mp3"},
        {"net_calmant", "静谧琴语", "舒缓钢琴", "3:11", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Calmant.mp3"},
        {"net_meditation", "冥想即兴曲", "冥想纯音", "3:43", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Meditation%20Impromptu%2003.mp3"},
        {"net_bluepaint", "静蓝画室", "柔和氛围", "2:19", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Blue%20Paint.mp3"},
        {"net_ethereal", "空灵云境", "长时深度", "14:43", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Ethereal%20Relaxation.mp3"}
    };

    static int recordingOf(String key) {
        for (int i = 0; i < RECORDINGS.length; i++) {
            if (SOUNDS[i][0].equals(key)) return RECORDINGS[i];
        }
        return 0;
    }

    static String onlineUrlOf(String key) {
        if (key == null) return null;
        for (String[] track : ONLINE_TRACKS) {
            if (track[0].equals(key)) return track[4];
        }
        return null;
    }

    static boolean isOnline(String key) { return onlineUrlOf(key) != null; }
    static boolean isLocal(String key) { return KEY_LOCAL.equals(key); }
    static boolean isExtended(String key) { return isOnline(key) || isLocal(key); }

    private volatile Thread worker;
    private volatile float gain = 0.45f;

    static String labelOf(String key) {
        for (String[] sound : SOUNDS) if (sound[0].equals(key)) return sound[1];
        for (String[] track : ONLINE_TRACKS) if (track[0].equals(key)) return track[1];
        if (KEY_LOCAL.equals(key)) return "本地音乐";
        return SOUNDS[0][1];
    }

    static String labelOf(Context c, String key) {
        if (KEY_LOCAL.equals(key) && c != null) {
            String name = Store.getCustomAudioName(c);
            if (!name.isEmpty()) return "本地 · " + name;
        }
        return labelOf(key);
    }

    void setGain(float value) { gain = value; }

    void start(String key) {
        stop();
        Thread next = new Thread(() -> loop(key), "GrowAmbientAudio");
        next.setDaemon(true);
        worker = next;
        next.start();
    }

    void stop() {
        Thread previous = worker;
        worker = null;
        if (previous != null) previous.interrupt();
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

    private void loop(String mode) {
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

            while (worker == Thread.currentThread()) {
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
                if (worker == Thread.currentThread()) track.write(pcm, 0, pcm.length);
            }
        } catch (Throwable ignored) {
        } finally {
            if (track != null) {
                try { track.stop(); } catch (Throwable ignored) {}
                try { track.release(); } catch (Throwable ignored) {}
            }
        }
    }
}
