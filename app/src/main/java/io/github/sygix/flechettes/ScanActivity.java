package io.github.sygix.flechettes;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ScanActivity extends GameScreen {
    private static final int CAPTURE = 41;
    private static final int GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private VoiceModels models;
    private File file;
    private boolean takingPhoto;
    private volatile boolean closed;
    private BoardScan board;
    private BoardView image;
    private LinearLayout labels;
    private TextView submit;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        models = new VoiceModels(this);
        createPage();
        if (state != null && state.containsKey("photo")) {
            file = new File(getCacheDir(), state.getString("photo"));
            takingPhoto = state.getBoolean("taking");
            if (!takingPhoto) analyze(state.getDoubleArray("points"));
        } else if (models.scannerAvailable()) {
            capture();
        } else {
            setup(null);
        }
    }

    private void heading() {
        content.removeAllViews();
        LinearLayout bar = row();
        bar.addView(text("Scanner la cible", 23, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("Retour", false, this::finish));
        section(content, bar, 0);
        status = text("", 15, MUTED, false);
        section(content, status, 12);
    }

    private void setup(String error) {
        heading();
        status.setText(error == null
                ? "Après la volée, cadre la cible entière au centre, avec le 20 en haut. L’analyse se fait sur ton téléphone."
                : error);
        if (!models.scannerAvailable()) {
            section(content, button("Télécharger le modèle · 2,4 Mo", true, this::download), 16);
            section(content, text("Modèle Instadarts · AGPL-3.0-only", 13, MUTED, false), 12);
        } else {
            section(content, button("Prendre une photo", true, this::capture), 16);
        }
        section(content, button("Saisir au pavé", false, this::manual), 8);
    }

    private void manual() {
        setResult(RESULT_FIRST_USER);
        finish();
    }

    private void download() {
        heading();
        status.setText("Téléchargement du modèle…");
        worker.execute(() -> {
            try {
                models.downloadScanner(percent -> runOnUiThread(() -> status.setText(
                        "Téléchargement du modèle · " + percent + " %")), () -> closed);
                runOnUiThread(() -> {
                    if (!closed && !isFinishing()) capture();
                });
            } catch (IOException | SecurityException error) {
                runOnUiThread(() -> setup("Téléchargement interrompu. Vérifie ta connexion et réessaie."));
            }
        });
    }

    private void capture() {
        heading();
        status.setText("Cadre la cible entière au centre de la photo.");
        clearFile();
        board = null;
        try {
            file = File.createTempFile("board-", ".jpg", getCacheDir());
            Uri uri = PhotoProvider.uri(this, file.getName());
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            intent.setClipData(ClipData.newRawUri("Cible", uri));
            intent.addFlags(GRANTS);
            takingPhoto = true;
            startActivityForResult(intent, CAPTURE);
        } catch (IOException | ActivityNotFoundException | SecurityException error) {
            takingPhoto = false;
            clearFile();
            setup("Impossible d’ouvrir l’appareil photo. Tu peux saisir la volée au pavé.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CAPTURE) return;
        takingPhoto = false;
        if (result != RESULT_OK || file == null) {
            finish();
            return;
        }
        revokeUriPermission(PhotoProvider.uri(this, file.getName()), GRANTS);
        analyze(null);
    }

    private void analyze(double[] restored) {
        heading();
        status.setText("Recherche des pointes sur la cible…");
        File snapshot = file;
        worker.execute(() -> {
            try {
                Bitmap photo = PhotoReader.read(snapshot);
                BoardScan result = PhotoReader.detect(photo, models.scannerFile());
                runOnUiThread(() -> {
                    if (closed || isFinishing()) return;
                    if (result == null) {
                        setup("Cible mal cadrée. Garde tout l’anneau des doubles visible et le 20 en haut.");
                        return;
                    }
                    board = result;
                    if (restored != null) {
                        board.tips.clear();
                        for (int i = 0; i < restored.length; i += 2) {
                            board.tips.add(new BoardScan.Point(restored[i], restored[i + 1]));
                        }
                    }
                    review(photo);
                });
            } catch (IOException | RuntimeException | LinkageError error) {
                runOnUiThread(() -> {
                    if (!closed) setup("Impossible d’analyser cette photo. Reprends-la ou utilise le pavé.");
                });
            }
        });
    }

    private void review(Bitmap photo) {
        heading();
        status.setText("Déplace les repères ou touche une pointe oubliée. Touche son score pour la retirer.");
        image = new BoardView(photo);
        section(content, image, 12);
        labels = row();
        section(content, labels, 10);
        submit = button("", true, this::accept);
        section(content, submit, 12);
        LinearLayout tools = row();
        weighted(tools, button("Reprendre", false, this::capture), 6);
        weighted(tools, button("Tout effacer", false, () -> {
            board.tips.clear();
            status.setText("Touche chaque pointe dans l’ordre des lancers.");
            refresh();
        }), 6);
        section(content, tools, 8);
        section(content, text("Pour respecter l’ordre des lancers, efface les repères puis touche les pointes dans l’ordre.", 13, MUTED, false), 8);
        section(content, button("Saisir au pavé", false, this::manual), 8);
        refresh();
    }

    private void refresh() {
        labels.removeAllViews();
        int total = 0;
        for (int i = 0; i < board.tips.size(); i++) {
            BoardScan.Point point = board.tips.get(i);
            ScoreInput.Hit hit = board.hit(point);
            total += hit.points();
            TextView label = button((i + 1) + " · " + hit.label() + " ×", false, () -> {
                board.tips.remove(point);
                refresh();
            });
            label.setPadding(dp(2), dp(6), dp(2), dp(6));
            weighted(labels, label, 6);
        }
        boolean empty = board.tips.isEmpty();
        submit.setEnabled(!empty);
        submit.setAlpha(empty ? 0.6f : 1f);
        submit.setText(empty ? "Touche les pointes sur la photo"
                : getIntent().getBooleanExtra("cricket", false) ? "Vérifier la volée" : "Vérifier · " + total + " pts");
        image.invalidate();
    }

    private void accept() {
        List<ScoreInput.Hit> hits = new ArrayList<>();
        for (BoardScan.Point point : board.tips) hits.add(board.hit(point));
        setResult(RESULT_OK, new Intent().putExtra("score", ScoreInput.fromHits(hits).encoded()));
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (file != null) out.putString("photo", file.getName());
        out.putBoolean("taking", takingPhoto);
        if (board == null) return;
        double[] points = new double[board.tips.size() * 2];
        for (int i = 0; i < board.tips.size(); i++) {
            points[2*i] = board.tips.get(i).x();
            points[2*i+1] = board.tips.get(i).y();
        }
        out.putDoubleArray("points", points);
    }

    private void clearFile() {
        if (file == null) return;
        revokeUriPermission(PhotoProvider.uri(this, file.getName()), GRANTS);
        file.delete();
        file = null;
    }

    @Override protected void onDestroy() {
        closed = true;
        worker.shutdownNow();
        if (isFinishing()) clearFile();
        super.onDestroy();
    }

    private final class BoardView extends View {
        private final Bitmap photo;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private int moving = -1;

        BoardView(Bitmap photo) {
            super(ScanActivity.this);
            this.photo = photo;
            setContentDescription("Photo de la cible et positions des pointes");
        }

        @Override protected void onMeasure(int width, int height) {
            int side = MeasureSpec.getSize(width);
            setMeasuredDimension(side, side);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawBitmap(photo, null, new Rect(0, 0, getWidth(), getHeight()), pen);
            float scale = (float) getWidth() / BoardScan.SIZE;
            pen.setTextAlign(Paint.Align.CENTER);
            pen.setTextSize(dp(12));
            for (int i = 0; i < board.tips.size(); i++) {
                BoardScan.Point point = board.tips.get(i);
                float x = (float) point.x() * scale;
                float y = (float) point.y() * scale;
                pen.setStyle(Paint.Style.STROKE);
                pen.setStrokeWidth(dp(4));
                pen.setColor(Color.BLACK);
                canvas.drawCircle(x, y, dp(8), pen);
                pen.setStrokeWidth(dp(2));
                pen.setColor(ACCENT);
                canvas.drawCircle(x, y, dp(8), pen);
                pen.setStyle(Paint.Style.FILL);
                canvas.drawCircle(x, y, dp(1), pen);
                canvas.drawCircle(x, y - dp(21), dp(9), pen);
                pen.setColor(INK);
                canvas.drawText(Integer.toString(i + 1), x, y - dp(17), pen);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            double scale = (double) BoardScan.SIZE / getWidth();
            BoardScan.Point point = new BoardScan.Point(Math.max(0, Math.min(getWidth(), event.getX())) * scale,
                    Math.max(0, Math.min(getHeight(), event.getY())) * scale);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    double distance = dp(15) * scale;
                    moving = -1;
                    for (int i = 0; i < board.tips.size(); i++) {
                        double gap = point.distance(board.tips.get(i));
                        if (gap < distance) {
                            moving = i;
                            distance = gap;
                        }
                    }
                    if (moving < 0 && board.tips.size() < 3) {
                        moving = board.tips.size();
                        board.tips.add(point);
                        refresh();
                    }
                    if (moving < 0) return false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (moving >= 0) {
                        board.tips.set(moving, point);
                        refresh();
                    }
                }
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    moving = -1;
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
            }
            return true;
        }
    }
}
