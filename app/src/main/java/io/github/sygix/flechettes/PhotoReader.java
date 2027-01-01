package io.github.sygix.flechettes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.media.ExifInterface;

import org.tensorflow.lite.Interpreter;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

final class PhotoReader {
    private PhotoReader() {}

    static Bitmap read(File file) throws IOException {
        int orientation = new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
        BitmapRegionDecoder decoder = BitmapRegionDecoder.newInstance(file.getPath(), false);
        if (decoder == null) throw new IOException("Image illisible");
        Bitmap crop;
        try {
            int side = Math.min(decoder.getWidth(), decoder.getHeight());
            int left = (decoder.getWidth() - side) / 2;
            int top = (decoder.getHeight() - side) / 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = Math.max(1, Integer.highestOneBit(side / BoardScan.SIZE));
            crop = decoder.decodeRegion(new Rect(left, top, left + side, top + side), options);
        } finally {
            decoder.recycle();
        }
        if (crop == null) throw new IOException("Photo indisponible");
        Matrix transform = new Matrix();
        transform.setRotate(switch (orientation) {
            case 3, 4 -> 180;
            case 5, 6 -> 90;
            case 7, 8 -> -90;
            default -> 0;
        });
        if (orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7) {
            transform.postScale(-1, 1);
        }
        Bitmap upright = Bitmap.createBitmap(crop, 0, 0, crop.getWidth(), crop.getHeight(), transform, true);
        return Bitmap.createScaledBitmap(upright, BoardScan.SIZE, BoardScan.SIZE, true);
    }

    static BoardScan detect(Bitmap photo, File model) {
        int size = BoardScan.SIZE;
        int count = size * size;
        ByteBuffer input = ByteBuffer.allocateDirect(count * 3 * Float.BYTES).order(ByteOrder.nativeOrder());
        FloatBuffer plane = input.asFloatBuffer();
        int[] row = new int[size];
        long brightness = 0;
        for (int y = 0; y < size; y += 8) {
            photo.getPixels(row, 0, size, 0, y, size, 1);
            for (int rgb : row) brightness += ((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255);
        }
        double gamma = brightness < count / 8 * 3 * 64 ? 0.65 : 1;
        float[] channel = new float[256];
        for (int i = 0; i < channel.length; i++) channel[i] = (float) Math.pow(i / 255.0, gamma);
        for (int y = 0; y < size; y++) {
            photo.getPixels(row, 0, size, 0, y, size, 1);
            for (int x = 0; x < size; x++) {
                int i = y * size + x;
                int rgb = row[x];
                plane.put(i, channel[(rgb >> 16) & 255]);
                plane.put(i + count, channel[(rgb >> 8) & 255]);
                plane.put(i + 2 * count, channel[rgb & 255]);
            }
        }

        Interpreter.Options options = new Interpreter.Options().setNumThreads(3);
        try (Interpreter net = new Interpreter(model, options)) {
            float[][][] anchors = new float[1][10][900];
            float[][][] tips = new float[1][3][14400];
            Map<Integer, Object> output = new HashMap<>();
            output.put(0, anchors);
            output.put(1, tips);
            net.runForMultipleInputsOutputs(new Object[]{input}, output);
            return BoardScan.detect(anchors[0], tips[0]);
        }
    }
}
