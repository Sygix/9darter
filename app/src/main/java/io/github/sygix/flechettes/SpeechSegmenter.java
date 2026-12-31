package io.github.sygix.flechettes;

import java.util.Arrays;

final class SpeechSegmenter {
    static final int SAMPLE_RATE = 16_000;
    static final int FRAME_SAMPLES = 1024;
    private static final int PRE_ROLL = 6;
    private static final int START_LIMIT = 250;
    private static final int MAX_SPEECH_FRAMES = 240;
    private static final int END_PAUSE_FRAMES = 14;
    private static final int MIN_VOICED_FRAMES = 3;

    enum State { WAITING, SPEECH, COMPLETE, SILENT }

    private final short[] preRoll = new short[PRE_ROLL * FRAME_SAMPLES];
    private final short[] audio = new short[(MAX_SPEECH_FRAMES + PRE_ROLL) * FRAME_SAMPLES];
    private int framesSeen;
    private int consecutiveVoiced;
    private int totalVoiced;
    private int quietFrames;
    private int recordedFrames;
    private boolean started;

    State accept(short[] frame, float probability) {
        framesSeen++;
        if (!started) {
            int position = (framesSeen - 1) % PRE_ROLL;
            System.arraycopy(frame, 0, preRoll, position * FRAME_SAMPLES, FRAME_SAMPLES);
            consecutiveVoiced = probability >= 0.58f ? consecutiveVoiced + 1 : 0;
            if (consecutiveVoiced < 2) {
                return framesSeen >= START_LIMIT ? State.SILENT : State.WAITING;
            }
            int count = Math.min(framesSeen, PRE_ROLL);
            for (int i = 0; i < count; i++) {
                int source = (framesSeen - count + i) % PRE_ROLL;
                System.arraycopy(preRoll, source * FRAME_SAMPLES, audio, i * FRAME_SAMPLES, FRAME_SAMPLES);
            }
            started = true;
            totalVoiced = consecutiveVoiced;
            recordedFrames = count;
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
        return State.SPEECH;
    }

    short[] utterance() {
        int keepFrames = recordedFrames - Math.max(0, quietFrames - 4);
        return Arrays.copyOf(audio, keepFrames * FRAME_SAMPLES);
    }
}
