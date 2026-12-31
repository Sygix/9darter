package io.github.sygix.flechettes;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

final class VoiceModels {
    private record Model(String url, String name, long size, String sha256) {}

    private static final Model SPEECH = new Model(
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/"
                    + "ggml-base-q5_1.bin",
            "ggml-base-q5_1.bin", 59_707_625, "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898");
    private static final Model VAD = new Model(
            "https://huggingface.co/ggml-org/whisper-vad/resolve/9ffd54a1e1ee413ddf265af9913beaf518d1639b/"
                    + "ggml-silero-v6.2.0.bin",
            "ggml-silero-v6.2.0.bin", 885_098, "2aa269b785eeb53a82983a20501ddf7c1d9c48e33ab63a41391ac6c9f7fb6987");

    private final File directory;

    VoiceModels(Context context) {
        directory = new File(context.getNoBackupFilesDir(), "voice");
    }

    boolean available() {
        return file(SPEECH).length() == SPEECH.size() && file(VAD).length() == VAD.size();
    }

    String speechPath() {
        return file(SPEECH).getAbsolutePath();
    }

    String vadPath() {
        return file(VAD).getAbsolutePath();
    }

    void download(IntConsumer progress, BooleanSupplier cancelled) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Dossier vocal indisponible.");
        }
        fetch(SPEECH, 0, progress, cancelled);
        fetch(VAD, SPEECH.size(), progress, cancelled);
        progress.accept(100);
    }

    private File file(Model model) {
        return new File(directory, model.name());
    }

    private void fetch(Model model, long previousBytes, IntConsumer progress, BooleanSupplier cancelled)
            throws IOException {
        if (file(model).length() == model.size()) return;
        File partial = File.createTempFile("model-", ".part", directory);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(model.url()).openConnection();
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(20_000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("Téléchargement indisponible.");
            }
            MessageDigest digest = sha256();
            long copied = 0;
            int lastProgress = -1;
            try (InputStream input = new DigestInputStream(connection.getInputStream(), digest);
                    FileOutputStream output = new FileOutputStream(partial)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (cancelled.getAsBoolean()) throw new IOException("Téléchargement interrompu.");
                    copied += count;
                    if (copied > model.size()) throw new IOException("Taille du modèle inattendue.");
                    output.write(buffer, 0, count);
                    int percent = (int) (100 * (previousBytes + copied) / (SPEECH.size() + VAD.size()));
                    if (percent != lastProgress) {
                        progress.accept(percent);
                        lastProgress = percent;
                    }
                }
            }
            if (copied != model.size() || !model.sha256().equals(hex(digest.digest()))) {
                throw new IOException("Le modèle téléchargé est incomplet ou invalide.");
            }
            Files.move(partial.toPath(), file(model).toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            if (connection != null) connection.disconnect();
            if (partial.exists()) partial.delete();
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            text.append(Character.forDigit((value & 0xff) >>> 4, 16));
            text.append(Character.forDigit(value & 0xf, 16));
        }
        return text.toString();
    }
}
