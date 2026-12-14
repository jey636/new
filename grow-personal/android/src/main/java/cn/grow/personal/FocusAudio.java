package cn.grow.personal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

/** One player per screen. All transport and focus callbacks run on the main thread. */
final class FocusAudio {
    private final Context context;
    private final AudioManager audio;
    private final AudioFocusRequest request;
    private final Runnable onStopped;
    private final AmbientAudio ambience = new AmbientAudio();
    private MediaPlayer music;
    private String key;
    private boolean ownsRequest;
    private boolean playing;
    private boolean preparing;
    private int sessionGen;
    private float volume;
    private final BroadcastReceiver unplugged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) interrupt();
        }
    };

    FocusAudio(Context context, Runnable onStopped) {
        this.context = context;
        this.onStopped = onStopped;
        audio = context.getSystemService(AudioManager.class);
        request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(this::focusChanged)
            .build();
        setVolume(Store.settingsDb(context).getInt("focusVolume", 45));
    }

    void setVolume(int percent) {
        volume = Math.max(0, Math.min(100, percent)) / 100f;
        ambience.setGain(volume);
        if (music != null && !preparing) {
            try { music.setVolume(volume, volume); } catch (Throwable ignored) {}
        }
    }

    int volumePercent() { return Math.round(volume * 100); }

    void play(String sound) {
        if (sound == null || sound.isEmpty()) sound = AmbientAudio.DEFAULT_KEY;
        if (!sound.equals(key)) {
            stop();
            key = sound;
        }
        if (playing) return;
        if (!ownsRequest) {
            if (audio == null || audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                unavailable();
                return;
            }
            ownsRequest = true;
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(unplugged, filter, Context.RECEIVER_NOT_EXPORTED);
            else context.registerReceiver(unplugged, filter);
        }
        int id = AmbientAudio.recordingOf(sound);
        String onlineUrl = AmbientAudio.onlineUrlOf(sound);
        boolean isLocal = AmbientAudio.isLocal(sound);
        if (id != 0) {
            if (music == null) {
                music = MediaPlayer.create(context, id);
                if (music == null) {
                    unavailable();
                    return;
                }
                music.setOnErrorListener((player, what, extra) -> {
                    if (music == player) unavailable();
                    return true;
                });
                music.setLooping(true);
                music.setVolume(volume, volume);
            }
            music.start();
            playing = true;
        } else if (onlineUrl != null || isLocal) {
            if (music != null && !preparing) {
                music.setVolume(volume, volume);
                music.start();
                playing = true;
                return;
            }
            if (isLocal && Store.getCustomAudioUri(context).isEmpty()) {
                Toast.makeText(context, "尚未导入本地音乐，已切换为内置圆舞曲", Toast.LENGTH_SHORT).show();
                Store.setAmbientSound(context, AmbientAudio.DEFAULT_KEY);
                play(AmbientAudio.DEFAULT_KEY);
                return;
            }
            final int gen = ++sessionGen;
            final boolean isStream = onlineUrl != null;
            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
                if (isStream) {
                    mp.setDataSource(onlineUrl);
                } else {
                    mp.setDataSource(context, Uri.parse(Store.getCustomAudioUri(context)));
                }
                mp.setLooping(true);
                mp.setOnPreparedListener(player -> {
                    if (music != player || sessionGen != gen || !playing) {
                        try { player.release(); } catch (Throwable ignored) {}
                        return;
                    }
                    preparing = false;
                    player.setVolume(volume, volume);
                    player.start();
                });
                mp.setOnErrorListener((player, what, extra) -> {
                    if (music == player && sessionGen == gen) {
                        preparing = false;
                        fallbackOrFail(isStream);
                    }
                    return true;
                });
                music = mp;
                preparing = true;
                playing = true;
                mp.prepareAsync();
                if (isStream) {
                    Toast.makeText(context, "正在缓冲网络曲目：" + AmbientAudio.labelOf(sound), Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable err) {
                try { mp.release(); } catch (Throwable ignored) {}
                music = null;
                preparing = false;
                playing = false;
                fallbackOrFail(isStream);
            }
        } else {
            ambience.start(sound);
            playing = true;
        }
    }

    private void fallbackOrFail(boolean wasStream) {
        if (music != null) {
            try { music.release(); } catch (Throwable ignored) {}
            music = null;
        }
        preparing = false;
        playing = false;
        if (wasStream) {
            Toast.makeText(context, "网络曲目暂不可用，已自动切回离线圆舞曲", Toast.LENGTH_SHORT).show();
            key = null;
            play(AmbientAudio.DEFAULT_KEY);
        } else {
            Toast.makeText(context, "本地音频读取失败，请重新选择文件", Toast.LENGTH_SHORT).show();
            interrupt();
        }
    }

    private void focusChanged(int change) {
        if (!ownsRequest) return;
        if (change == AudioManager.AUDIOFOCUS_LOSS) interrupt();
        else if (change == AudioManager.AUDIOFOCUS_GAIN) play(key);
        else suspendPlayback();
    }

    private void suspendPlayback() {
        if (preparing && music != null) {
            sessionGen++;
            try { music.release(); } catch (Throwable ignored) {}
            music = null;
            preparing = false;
        } else if (playing && music != null) {
            try { music.pause(); } catch (Throwable ignored) {}
        }
        ambience.stop();
        playing = false;
    }

    void pause() {
        suspendPlayback();
        if (ownsRequest) {
            ownsRequest = false;
            try { context.unregisterReceiver(unplugged); } catch (Throwable ignored) {}
            audio.abandonAudioFocusRequest(request);
        }
    }

    void stop() {
        sessionGen++;
        preparing = false;
        pause();
        if (music != null) {
            try { music.release(); } catch (Throwable ignored) {}
            music = null;
        }
        key = null;
    }

    private void interrupt() {
        stop();
        onStopped.run();
    }

    private void unavailable() {
        playing = false;
        interrupt();
        Toast.makeText(context, "暂时无法播放，请稍后重试", Toast.LENGTH_SHORT).show();
    }
}
