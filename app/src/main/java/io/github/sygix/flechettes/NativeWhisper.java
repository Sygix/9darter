package io.github.sygix.flechettes;

final class NativeWhisper {
    static {
        System.loadLibrary("darts_voice");
    }

    private NativeWhisper() {}

    static native long open(String speechModel, String vadModel);
    static native void resetVoiceActivity(long model);
    static native float voiceProbability(long model, short[] frame);
    static native byte[] transcribe(long model, short[] audio, int threads, String hint, boolean quick);
    static native boolean uncertainNumber(long model);
    static native void close(long model);
}
