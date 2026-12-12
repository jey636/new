package cn.grow.personal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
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
        if (music != null) music.setVolume(volume, volume);
    }

    int volumePercent() { return Math.round(volume * 100); }

    void play(String sound) {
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
        int id = 0;
        if (AmbientAudio.DEFAULT_KEY.equals(sound)) id = R.raw.chopin_waltz;
        if ("prelude".equals(sound)) id = R.raw.chopin_prelude;
        if (id == 0) {
            ambience.start(sound);
        } else {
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
        }
        playing = true;
    }

    private void focusChanged(int change) {
        if (!ownsRequest) return;
        if (change == AudioManager.AUDIOFOCUS_LOSS) interrupt();
        else if (change == AudioManager.AUDIOFOCUS_GAIN) play(key);
        else suspendPlayback();
    }

    private void suspendPlayback() {
        if (playing && music != null) music.pause();
        ambience.stop();
        playing = false;
    }

    void pause() {
        suspendPlayback();
        if (ownsRequest) {
            ownsRequest = false;
            context.unregisterReceiver(unplugged);
            audio.abandonAudioFocusRequest(request);
        }
    }

    void stop() {
        pause();
        if (music != null) {
            music.release();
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
