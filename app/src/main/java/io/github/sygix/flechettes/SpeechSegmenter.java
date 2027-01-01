package io.github.sygix.flechettes;

import java.util.Arrays;

final class SpeechSegmenter {
    static final int SAMPLE_RATE = 16_000;
    static final int FRAME_SAMPLES = 1024;
    private static final int PRE_ROLL = 6;
    private static final int MAX_SPEECH_FRAMES = 240;
    private static final int PREVIEW_PAUSE_FRAMES = 8;
    private static final int END_PAUSE_FRAMES = 15;
    private static final int MIN_VOICED_FRAMES = 3;

    enum State { WAITING, SPEECH, PREVIEW, COMPLETE, SILENT }

    private final short[] preRoll = new short[PRE_ROLL * FRAME_SAMPLES];
    private final short[] audio = new short[(MAX_SPEECH_FRAMES + PRE_ROLL) * FRAME_SAMPLES];
    private int preRollPosition;
    private int preRollCount;
    private int consecutiveVoiced;
    private int totalVoiced;
    private int quietFrames;
    private int recordedFrames;
    private boolean started;

    State accept(short[] frame, float probability) {
        if (!started) {
            System.arraycopy(frame, 0, preRoll, preRollPosition * FRAME_SAMPLES, FRAME_SAMPLES);
            preRollPosition = (preRollPosition + 1) % PRE_ROLL;
            preRollCount = Math.min(preRollCount + 1, PRE_ROLL);
            consecutiveVoiced = probability >= 0.58f ? consecutiveVoiced + 1 : 0;
            if (consecutiveVoiced < 2) return State.WAITING;
            for (int i = 0; i < preRollCount; i++) {
                int source = (preRollPosition - preRollCount + PRE_ROLL + i) % PRE_ROLL;
                System.arraycopy(preRoll, source * FRAME_SAMPLES, audio, i * FRAME_SAMPLES, FRAME_SAMPLES);
            }
            started = true;
            totalVoiced = consecutiveVoiced;
            recordedFrames = preRollCount;
            return State.SPEECH;
        }

        System.arraycopy(frame, 0, audio, recordedFrames * FRAME_SAMPLES, FRAME_SAMPLES);
        recordedFrames++;
        if (probability >= 0.36f) {
            totalVoiced++;
            quietFrames = 0;
        } else {
            quietFrames++;
        }
        if (quietFrames >= END_PAUSE_FRAMES || recordedFrames >= MAX_SPEECH_FRAMES) {
            return totalVoiced >= MIN_VOICED_FRAMES ? State.COMPLETE : State.SILENT;
        }
        if (quietFrames == PREVIEW_PAUSE_FRAMES && totalVoiced >= MIN_VOICED_FRAMES) return State.PREVIEW;
        return State.SPEECH;
    }

    boolean resumedSpeech() {
        return started && quietFrames == 0;
    }

    boolean canFinishPreview() {
        return quietFrames >= 10;
    }

    void reset() {
        started = false;
        preRollPosition = 0;
        preRollCount = 0;
        consecutiveVoiced = 0;
        totalVoiced = 0;
        quietFrames = 0;
        recordedFrames = 0;
    }

    short[] utterance() {
        int keepFrames = recordedFrames - Math.max(0, quietFrames - 4);
        return Arrays.copyOf(audio, keepFrames * FRAME_SAMPLES);
    }
}
