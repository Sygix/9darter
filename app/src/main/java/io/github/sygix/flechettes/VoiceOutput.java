package io.github.sygix.flechettes;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;
import java.util.function.Consumer;

final class VoiceOutput {
    private record Announcement(String id, String text, Consumer<Boolean> completion) {}

    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextToSpeech engine;
    private Announcement active;
    private Runnable timeout;
    private long nextId;
    private boolean initialised;
    private boolean ready;
    private boolean closed;

    VoiceOutput(Context context) {
        engine = new TextToSpeech(context.getApplicationContext(), status -> main.post(() -> initialise(status)));
    }

    void say(String text, Consumer<Boolean> completion) {
        if (closed) return;
        cancel();
        active = new Announcement(Long.toString(++nextId), text, completion);
        if (initialised) play();
        else setTimeout(active.id(), 6000);
    }

    void cancel() {
        active = null;
        clearTimeout();
        if (ready) engine.stop();
    }

    void close() {
        cancel();
        closed = true;
        engine.shutdown();
    }

    private void initialise(int status) {
        if (closed) return;
        initialised = true;
        if (status == TextToSpeech.SUCCESS) {
            engine.setSpeechRate(1.08f);
            engine.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            ready = engine.setLanguage(Locale.FRANCE) >= TextToSpeech.LANG_AVAILABLE
                    && engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {}

                        @Override
                        public void onDone(String utteranceId) {
                            main.post(() -> finish(utteranceId, true));
                        }

                        @Override
                        public void onError(String utteranceId) {
                            main.post(() -> finish(utteranceId, false));
                        }
                    }) == TextToSpeech.SUCCESS;
        }
        if (active != null) play();
    }

    private void play() {
        Announcement announcement = active;
        if (!ready || engine.speak(announcement.text(), TextToSpeech.QUEUE_FLUSH, null, announcement.id())
                != TextToSpeech.SUCCESS) {
            finish(announcement.id(), false);
            return;
        }
        setTimeout(announcement.id(), 45000);
    }

    private void setTimeout(String id, long delay) {
        clearTimeout();
        timeout = () -> finish(id, false);
        main.postDelayed(timeout, delay);
    }

    private void clearTimeout() {
        if (timeout != null) main.removeCallbacks(timeout);
        timeout = null;
    }

    private void finish(String id, boolean spoken) {
        if (active == null || !active.id().equals(id)) return;
        Consumer<Boolean> completion = active.completion();
        active = null;
        clearTimeout();
        if (!spoken && ready) engine.stop();
        completion.accept(spoken);
    }
}
