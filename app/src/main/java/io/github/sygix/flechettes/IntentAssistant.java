package io.github.sygix.flechettes;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class IntentAssistant {
    private static final String TAG = "DartsIntent";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final VoiceModels models;
    private Download download;
    private Request active;
    private boolean modelMayBeOpen;
    private long model;

    IntentAssistant(Context context) {
        models = new VoiceModels(context);
    }

    boolean supported() {
        return Process.is64Bit();
    }

    boolean available() {
        return supported() && models.intentAvailable();
    }

    void download(IntConsumer progress, Consumer<Boolean> complete) {
        Download task = new Download();
        download = task;
        worker.execute(() -> {
            boolean installed;
            try {
                models.downloadIntent(percent -> main.post(() -> {
                    if (download == task) progress.accept(percent);
                }), () -> task.cancelled);
                installed = true;
            } catch (IOException | SecurityException error) {
                if (!task.cancelled) Log.w(TAG, "Assistant model download failed", error);
                installed = false;
            }
            boolean success = installed;
            main.post(() -> {
                if (download != task) return;
                download = null;
                complete.accept(success);
            });
        });
    }

    void cancelDownload() {
        if (download != null) download.cancelled = true;
        download = null;
    }

    void resolve(VoiceInterpretation.Request input, boolean cricket, Consumer<VoiceInterpretation.Proposal> complete) {
        Request request = new Request();
        active = request;
        modelMayBeOpen = true;
        worker.execute(() -> {
            VoiceInterpretation.Proposal proposal = null;
            try {
                if (!request.cancelled) proposal = interpret(request, input, cricket);
            } catch (IllegalStateException | LinkageError error) {
                if (!request.cancelled) Log.w(TAG, "Assistant inference unavailable", error);
            }
            VoiceInterpretation.Proposal result = proposal;
            main.post(() -> {
                if (active != request) return;
                active = null;
                complete.accept(result);
            });
        });
    }

    private VoiceInterpretation.Proposal interpret(Request request, VoiceInterpretation.Request input, boolean cricket) {
        if (model == 0) model = NativeIntent.open(models.intentPath(), Runtime.getRuntime().availableProcessors());
        if (model == 0) throw new IllegalStateException("Unable to load the assistant model.");
        NativeIntent.ready(model);
        if (!request.attach(model)) return null;
        try {
            String result = NativeIntent.resolve(model, input.prompt(), input.grammar());
            return VoiceInterpretation.decode(result, cricket);
        } finally {
            request.detach();
        }
    }

    void cancel() {
        if (active != null) active.cancel();
        active = null;
    }

    void releaseModel() {
        cancel();
        if (!modelMayBeOpen) return;
        modelMayBeOpen = false;
        worker.execute(() -> {
            if (model != 0) {
                NativeIntent.close(model);
                model = 0;
            }
        });
    }

    void close() {
        cancelDownload();
        releaseModel();
        worker.shutdown();
    }

    private static final class Download {
        volatile boolean cancelled;
    }

    private static final class Request {
        volatile boolean cancelled;
        private long handle;

        synchronized boolean attach(long model) {
            if (cancelled) return false;
            handle = model;
            return true;
        }

        synchronized void detach() {
            handle = 0;
        }

        synchronized void cancel() {
            cancelled = true;
            if (handle != 0) NativeIntent.cancel(handle);
        }
    }
}
