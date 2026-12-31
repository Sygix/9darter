package io.github.sygix.flechettes;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class LocalVoice {
    enum Phase { LOADING, LISTENING, TRANSCRIBING }

    interface Listener {
        void onPhase(Phase phase);
        void onText(String text);
        void onError(String message);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final VoiceModels models;
    private volatile boolean closed;
    private Capture active;
    private long model;

    LocalVoice(Context context) {
        models = new VoiceModels(context);
    }

    boolean available() {
        return models.available();
    }

    void download(IntConsumer progress, Consumer<Boolean> complete) {
        worker.execute(() -> {
            boolean downloaded;
            try {
                models.download(percent -> main.post(() -> {
                    if (!closed) progress.accept(percent);
                }), () -> closed);
                downloaded = true;
            } catch (IOException | SecurityException error) {
                Log.w("DartsVoice", "Voice model download failed", error);
                downloaded = false;
            }
            boolean success = downloaded;
            main.post(() -> {
                if (!closed) complete.accept(success);
            });
        });
    }

    void listen(boolean cricket, Listener listener) {
        if (closed || active != null) return;
        Capture capture = new Capture(listener);
        active = capture;
        worker.execute(() -> runCapture(capture, cricket));
    }

    void cancel() {
        Capture capture = active;
        active = null;
        if (capture != null) capture.cancel();
    }

    void close() {
        closed = true;
        cancel();
        worker.execute(() -> {
            if (model != 0) NativeWhisper.close(model);
        });
        worker.shutdown();
    }

    private void runCapture(Capture capture, boolean cricket) {
        String text = "";
        String error = null;
        try {
            if (model == 0) {
                model = NativeWhisper.open(models.speechPath(), models.vadPath());
                if (model == 0) throw new IOException("Le modèle vocal n’a pas pu être chargé.");
            }
            if (capture.cancelled) return;
            NativeWhisper.resetVoiceActivity(model);
            short[] samples = record(capture);
            if (samples != null && !capture.cancelled) {
                phase(capture, Phase.TRANSCRIBING);
                int threads = Math.min(4, Runtime.getRuntime().availableProcessors());
                text = transcribe(samples, threads, true);
                if (!capture.cancelled && NaturalVoice.retryWithMoreContext(text, cricket)) {
                    text = transcribe(samples, threads, false);
                }
            }
        } catch (SecurityException unavailable) {
            error = "Le micro est indisponible. Autorise son accès ou utilise la saisie manuelle.";
        } catch (LinkageError unsupported) {
            error = "La voix locale est indisponible sur cet appareil. Tu peux saisir le score.";
        } catch (IOException | IllegalArgumentException | IllegalStateException failure) {
            Log.w("DartsVoice", "Local voice capture failed", failure);
            error = "La voix locale n’a pas pu analyser cette phrase. Réessaie ou saisis le score.";
        }
        finish(capture, text, error);
    }

    private String transcribe(short[] samples, int threads, boolean quick) throws IOException {
        byte[] result = NativeWhisper.transcribe(model, samples, threads, quick);
        if (result == null) throw new IOException("La transcription a échoué.");
        return new String(result, StandardCharsets.UTF_8).trim();
    }

    private short[] record(Capture capture) throws IOException {
        int minimum = AudioRecord.getMinBufferSize(SpeechSegmenter.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException("Le format du micro est indisponible.");
        AudioRecord recorder = new AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(SpeechSegmenter.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minimum, SpeechSegmenter.FRAME_SAMPLES * 6))
                .build();
        try {
            if (!capture.start(recorder)) return null;
            phase(capture, Phase.LISTENING);
            return readSpeech(capture, recorder);
        } finally {
            capture.release(recorder);
        }
    }

    private short[] readSpeech(Capture capture, AudioRecord recorder) throws IOException {
        short[] frame = new short[SpeechSegmenter.FRAME_SAMPLES];
        SpeechSegmenter segments = new SpeechSegmenter();
        int filled = 0;
        while (!capture.cancelled) {
            int read = recorder.read(frame, filled, frame.length - filled, AudioRecord.READ_BLOCKING);
            if (capture.cancelled) break;
            if (read <= 0) throw new IOException("Le micro ne renvoie plus d’audio.");
            filled += read;
            if (filled < frame.length) continue;
            filled = 0;

            float voice = NativeWhisper.voiceProbability(model, frame);
            if (voice < 0) throw new IOException("La détection de la voix a échoué.");
            switch (segments.accept(frame, voice)) {
                case COMPLETE -> { return segments.utterance(); }
                case SILENT -> {
                    segments.reset();
                    NativeWhisper.resetVoiceActivity(model);
                }
                default -> { }
            }
        }
        return null;
    }

    private void phase(Capture capture, Phase phase) {
        main.post(() -> {
            if (active == capture) capture.listener.onPhase(phase);
        });
    }

    private void finish(Capture capture, String text, String error) {
        main.post(() -> {
            if (active != capture) return;
            active = null;
            if (error == null) capture.listener.onText(text);
            else capture.listener.onError(error);
        });
    }

    private static final class Capture {
        final Listener listener;
        volatile boolean cancelled;
        private AudioRecord recorder;

        Capture(Listener listener) {
            this.listener = listener;
        }

        synchronized boolean start(AudioRecord source) {
            if (cancelled) return false;
            if (source.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IllegalStateException("Le micro n’a pas pu démarrer.");
            }
            source.startRecording();
            recorder = source;
            return true;
        }

        synchronized void cancel() {
            cancelled = true;
            if (recorder != null) stop(recorder);
        }

        synchronized void release(AudioRecord source) {
            if (recorder == source) recorder = null;
            stop(source);
            source.release();
        }

        private void stop(AudioRecord source) {
            try {
                if (source.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) source.stop();
            } catch (IllegalStateException ignored) {
                // The worker still releases the recorder if the audio device disconnects.
            }
        }
    }
}
