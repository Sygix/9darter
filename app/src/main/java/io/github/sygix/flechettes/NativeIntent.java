package io.github.sygix.flechettes;

final class NativeIntent {
    static {
        System.loadLibrary("darts_intent");
    }

    private NativeIntent() {}

    static native long open(String file, int threads);
    static native void ready(long model);
    static native String resolve(long model, String prompt, String grammar);
    static native void cancel(long model);
    static native void close(long model);
}
