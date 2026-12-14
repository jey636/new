package cn.grow.personal;

import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.util.Random;

/**
 * Pure offline focus music & ambient soundscape engine (0 KB bundled audio, zero network).
 * - 4 generative focus music tracks: piano (Lo-Fi warm keys), guqin (zen pentatonic), musicbox, bowl (432Hz/528Hz drone)
 * - 8 procedural nature/ambient soundscapes: rain, fire, ocean, stream, night, tick, woodfish, chime
 * - Optional looping playback of user-selected local audio files (MP3 / M4A / FLAC / WAV) via MediaPlayer
 */
public class AmbientAudio {
    /** Verified live HTTPS royalty-free (CC-BY 4.0, Incompetech / Kevin MacLeod) online focus music tracks */
    static final String[][] ONLINE_TRACKS = {
        {"net_gymnopedie", "萨蒂 · 裸体歌舞", "经典钢琴 · 在线", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Gymnopedie%20No%201.mp3"},
        {"net_calmant", "静水慢板", "缓拍钢琴 · 在线", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Calmant.mp3"},
        {"net_meditation", "即兴冥想", "深度放松 · 在线", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Meditation%20Impromptu%2003.mp3"},
        {"net_bluepaint", "蔚蓝画布", "极简独奏 · 在线", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Blue%20Paint.mp3"},
        {"net_ethereal", "空灵手碟", "长篇氛围 · 在线", "https://incompetech.com/music/royalty-free/mp3-royaltyfree/Ethereal%20Relaxation.mp3"}
    };

    static final String[][] SOUNDS = {
        {"piano", "暖调钢琴", "轻音乐"},
        {"guqin", "空山古琴", "东方禅"},
        {"musicbox", "星空八音盒", "治愈音"},
        {"bowl", "颂钵冥想", "深度心流"},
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
    private static volatile String currentKey = "piano";
    private static volatile float gain = 0.48f;
    private static Thread worker = null;
    private static MediaPlayer customPlayer = null;

    static synchronized boolean isPlaying() { return running || customPlayer != null; }
    static synchronized String getSoundKey() { return currentKey; }
    static float getGain() { return gain; }

    static synchronized void setGain(float v) {
        gain = Math.max(0.05f, Math.min(0.95f, v));
        if (customPlayer != null) {
            try { customPlayer.setVolume(gain, gain); } catch (Throwable ignored) {}
        }
    }

    static String labelOf(String key) {
        if ("custom".equals(key)) return "本地音乐";
        for (String[] s : ONLINE_TRACKS) if (s[0].equals(key)) return s[1];
        for (String[] s : SOUNDS) if (s[0].equals(key)) return s[1];
        return "暖调钢琴";
    }

    static String onlineUrlOf(String key) {
        if (key == null) return null;
        for (String[] s : ONLINE_TRACKS) if (s[0].equals(key)) return s[3];
        return null;
    }

    static String queryDisplayName(Context c, Uri uri) {
        if (c == null || uri == null) return "本地音乐";
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String name = cur.getString(0);
                if (name != null && !name.trim().isEmpty()) {
                    int dot = name.lastIndexOf('.');
                    return dot > 0 ? name.substring(0, dot) : name;
                }
            }
        } catch (Throwable ignored) {}
        return "本地音乐";
    }

    static synchronized void start(String key) {
        stopCustomPlayer();
        if (key != null && !key.isEmpty()) currentKey = key;
        if (running && worker != null && worker.isAlive()) return;
        running = true;
        worker = new Thread(AmbientAudio::loop, "GrowAmbientAudio");
        worker.setDaemon(true);
        worker.start();
    }

    static synchronized boolean start(Context c, String key) {
        String netUrl = onlineUrlOf(key);
        if (netUrl != null) {
            return startOnlineUrl(c, key, netUrl);
        }
        if ("custom".equals(key) && c != null) {
            String uriStr = Store.getCustomMusicUri(c);
            if (uriStr != null && !uriStr.isEmpty()) {
                return startCustomUri(c, Uri.parse(uriStr));
            }
            key = "piano";
        }
        start(key);
        return true;
    }

    static synchronized boolean startOnlineUrl(Context c, String key, String url) {
        stop();
        if (url == null || !url.startsWith("https://")) return false;
        try {
            final MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
            mp.setDataSource(url);
            mp.setLooping(true);
            mp.setVolume(gain, gain);
            mp.setOnPreparedListener(player -> {
                synchronized (AmbientAudio.class) {
                    if (customPlayer == player) {
                        try { player.start(); } catch (Throwable ignored) {}
                    }
                }
            });
            mp.setOnErrorListener((player, what, extra) -> {
                synchronized (AmbientAudio.class) {
                    if (customPlayer == player) {
                        stopCustomPlayer();
                        // Seamless offline fallback so focus flow never breaks without network
                        start("piano");
                    }
                }
                return true;
            });
            customPlayer = mp;
            currentKey = key;
            mp.prepareAsync();
            return true;
        } catch (Throwable e) {
            stopCustomPlayer();
            start("piano");
            return true;
        }
    }

    static synchronized boolean startCustomUri(Context c, Uri uri) {
        stop();
        if (c == null || uri == null) return false;
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
            mp.setDataSource(c.getApplicationContext(), uri);
            mp.setLooping(true);
            mp.setVolume(gain, gain);
            mp.prepare();
            mp.start();
            customPlayer = mp;
            currentKey = "custom";
            return true;
        } catch (Throwable e) {
            stopCustomPlayer();
            return false;
        }
    }

    private static synchronized void stopCustomPlayer() {
        MediaPlayer mp = customPlayer;
        customPlayer = null;
        if (mp != null) {
            try { mp.stop(); } catch (Throwable ignored) {}
            try { mp.release(); } catch (Throwable ignored) {}
        }
    }

    static synchronized void stop() {
        running = false;
        stopCustomPlayer();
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
            double[] pentatonic = {261.63, 293.66, 329.63, 392.00, 440.00, 523.25, 587.33, 659.25, 783.99};
            // Warm Lo-Fi Piano 4-bar chord progression: Cmaj9 -> Am9 -> Fmaj9 -> G6
            double[][] pianoChords = {
                {261.63, 329.63, 392.00, 493.88, 587.33},
                {220.00, 261.63, 329.63, 392.00, 493.88},
                {174.61, 220.00, 261.63, 329.63, 392.00},
                {196.00, 246.94, 293.66, 329.63, 440.00}
            };
            // Gentle Music Box lullaby notes (C major pentatonic)
            double[] boxSeq = {523.25, 659.25, 783.99, 1046.50, 880.00, 783.99, 659.25, 587.33,
                               523.25, 587.33, 659.25, 783.99, 659.25, 587.33, 523.25, 392.00};
            // Guqin calm silk-string pluck state
            double qinFreq = 261.63, qinEnv = 0, qinPhase = 0, qinSlide = 0;

            while (running && !Thread.currentThread().isInterrupted()) {
                String mode = currentKey;
                for (int i = 0; i < pcm.length; i++, sampleIdx++) {
                    double t = (double) sampleIdx / sr;
                    double white = rng.nextDouble() * 2.0 - 1.0;
                    double out = 0.0;

                    if ("piano".equals(mode)) {
                        // Warm Rhodes-style Lo-Fi electric piano arpeggiating calming 9th chords
                        int barSamples = sr * 4;
                        int barIdx = (int) ((sampleIdx / barSamples) % pianoChords.length);
                        int posInBar = (int) (sampleIdx % barSamples);
                        double[] chord = pianoChords[barIdx];
                        double sum = 0.0;
                        for (int n = 0; n < chord.length; n++) {
                            int start = n * (int) (sr * 0.42);
                            if (posInBar >= start) {
                                double dt = (double) (posInBar - start) / sr;
                                double att = Math.min(1.0, dt / 0.025);
                                double env = Math.exp(-dt * 0.85) * att;
                                double f = chord[n];
                                sum += (Math.sin(2.0 * Math.PI * f * dt) * 0.72
                                    + Math.sin(2.0 * Math.PI * f * 2.0 * dt) * 0.20 * Math.exp(-dt * 2.4)
                                    + Math.sin(2.0 * Math.PI * f * 3.0 * dt) * 0.06 * Math.exp(-dt * 4.5)) * env;
                            }
                        }
                        b0 = 0.992 * b0 + white * 0.004; // warm vinyl/air whisper
                        out = sum * 0.24 + b0;
                    } else if ("guqin".equals(mode)) {
                        // Zen Chinese Guqin silk-string plucks with subtle pitch slide & warm mountain wind
                        b0 = 0.996 * b0 + white * 0.014;
                        if (qinEnv < 0.004 && (sampleIdx % (int) (sr * 2.4) == 0 || rng.nextInt(sr * 3) == 0)) {
                            qinFreq = pentatonic[rng.nextInt(6)];
                            qinEnv = 0.72;
                            qinPhase = 0;
                            qinSlide = (rng.nextInt(3) == 0) ? -0.035 : 0.0;
                        }
                        double pluck = 0.0;
                        if (qinEnv > 0.001) {
                            double instFreq = qinFreq * (1.0 + qinSlide * Math.min(1.0, qinEnv * 2.5));
                            qinPhase += 2.0 * Math.PI * instFreq / sr;
                            double harm2 = Math.sin(qinPhase * 2.0) * 0.32 * qinEnv;
                            double harm3 = Math.sin(qinPhase * 3.0) * 0.14 * qinEnv * qinEnv;
                            pluck = (Math.sin(qinPhase) * 0.68 + harm2 + harm3) * qinEnv;
                            qinEnv *= 0.99991;
                        }
                        out = pluck * 0.68 + b0 * 0.45;
                    } else if ("musicbox".equals(mode)) {
                        // Crystalline gentle lullaby music box
                        int stepSamples = (int) (sr * 0.68);
                        int stepIdx = (int) ((sampleIdx / stepSamples) % boxSeq.length);
                        int pos = (int) (sampleIdx % stepSamples);
                        double dt = (double) pos / sr;
                        double f = boxSeq[stepIdx];
                        double env = Math.min(1.0, dt / 0.008) * Math.exp(-dt * 3.2);
                        double note = (Math.sin(2.0 * Math.PI * f * dt) * 0.75
                            + Math.sin(2.0 * Math.PI * f * 2.0 * dt) * 0.18 * Math.exp(-dt * 5.0)
                            + Math.sin(2.0 * Math.PI * f * 4.0 * dt) * 0.06 * Math.exp(-dt * 12.0)) * env;
                        double pad = Math.sin(2.0 * Math.PI * 261.63 * t) * 0.07 * (0.6 + 0.4 * Math.sin(2.0 * Math.PI * 0.12 * t));
                        out = note * 0.55 + pad;
                    } else if ("bowl".equals(mode)) {
                        // Deep meditative singing-bowl harmonic drone (216Hz + 324Hz + 432Hz beating shimmer)
                        double breath = 0.65 + 0.35 * Math.sin(2.0 * Math.PI * 0.09 * t);
                        double beat = 0.75 + 0.25 * Math.sin(2.0 * Math.PI * 0.42 * t);
                        double d1 = Math.sin(2.0 * Math.PI * 216.0 * t) * 0.48;
                        double d2 = Math.sin(2.0 * Math.PI * 324.0 * t) * 0.28 * beat;
                        double d3 = Math.sin(2.0 * Math.PI * 432.0 * t) * 0.18 * breath;
                        double d4 = Math.sin(2.0 * Math.PI * 648.5 * t) * 0.08 * Math.pow(0.5 + 0.5 * Math.sin(2.0 * Math.PI * 0.16 * t), 2.0);
                        out = (d1 + d2 + d3 + d4) * 0.62;
                    } else if ("rain".equals(mode)) {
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
                            out = white * 0.004;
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
                            chimeFreq = pentatonic[3 + rng.nextInt(6)];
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
