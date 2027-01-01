package io.github.sygix.flechettes;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public final class PadActivity extends GameScreen {
    private final List<ScoreInput.Hit> hits = new ArrayList<>();
    private boolean cricket;
    private boolean totalMode;
    private String digits = "";
    private int selected = -1;
    private int multiplier = 1;
    private TextView message;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        cricket = getIntent().getBooleanExtra("cricket", false);
        String score = state == null ? getIntent().getStringExtra("score") : state.getString("hits");
        if (score != null) {
            ScoreInput input = ScoreInput.parse(score, cricket);
            hits.addAll(input.hits);
            totalMode = hits.isEmpty();
            if (totalMode) digits = score;
        }
        if (state != null) {
            digits = state.getString("digits", "");
            totalMode = state.getBoolean("total");
            selected = state.getInt("selected", -1);
            multiplier = state.getInt("multiplier", 1);
        }
        createPage();
        render();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (!hits.isEmpty()) out.putString("hits", ScoreInput.fromHits(hits).encoded());
        out.putString("digits", digits);
        out.putBoolean("total", totalMode);
        out.putInt("selected", selected);
        out.putInt("multiplier", multiplier);
    }

    private void render() {
        content.removeAllViews();
        LinearLayout bar = row();
        bar.addView(text(getIntent().getStringExtra("player"), 23, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(key("Retour", false, this::finish));
        section(content, bar, 0);
        if (!cricket) {
            LinearLayout modes = row();
            weighted(modes, key("Fléchettes", !totalMode, () -> switchMode(false)), 6);
            weighted(modes, key("Total", totalMode, () -> switchMode(true)), 6);
            section(content, modes, 10);
        }

        LinearLayout display = panel();
        section(content, display, 10);
        message = text("", 14, MUTED, false);
        if (totalMode) {
            TextView value = text(digits.isEmpty() ? "—" : digits, 36, TEXT, true);
            value.setGravity(Gravity.CENTER);
            display.addView(value);
            message.setText("Total de la volée, de 0 à 180");
            numberPad();
        } else {
            LinearLayout slots = row();
            for (int i = 0; i < 3; i++) {
                int index = i;
                boolean filled = i < hits.size();
                TextView slot = key(filled ? hits.get(i).label() : "—", selected == i, () -> {
                    selected = selected == index || index >= hits.size() ? -1 : index;
                    multiplier = 1;
                    render();
                });
                slot.setContentDescription("Fléchette " + (i + 1) + (filled ? ", " + hits.get(i).label() : ", vide"));
                weighted(slots, slot, 5);
            }
            display.addView(slots);
            int total = hits.stream().mapToInt(ScoreInput.Hit::points).sum();
            String hint = selected >= 0 ? "Remplace la fléchette " + (selected + 1)
                    : hits.isEmpty() ? "Choisis une cible" : "Touche une case pour la corriger";
            message.setText(cricket ? hint : total + " pts · " + hint);
            dartPad();
        }
        section(display, message, 7);
        LinearLayout edit = row();
        weighted(edit, key("Effacer", false, this::remove), 6);
        weighted(edit, key("Tout effacer", false, () -> {
            if (totalMode) digits = "";
            else hits.clear();
            switchMode(totalMode);
        }), 6);
        section(content, edit, 10);
        TextView submit = key("Vérifier la volée", true, this::submit);
        boolean empty = totalMode ? digits.isEmpty() : hits.isEmpty();
        submit.setEnabled(!empty);
        submit.setAlpha(empty ? 0.45f : 1f);
        section(content, submit, 8);
    }

    private TextView key(String name, boolean primary, Runnable click) {
        TextView key = button(name, primary, click);
        key.setPadding(dp(3), dp(6), dp(3), dp(6));
        return key;
    }

    private void switchMode(boolean total) {
        totalMode = total;
        selected = -1;
        multiplier = 1;
        render();
    }

    private void numberPad() {
        for (int r = 0; r < 4; r++) {
            LinearLayout line = row();
            for (int c = 0; c < (r == 3 ? 1 : 3); c++) {
                int digit = r == 3 ? 0 : r * 3 + c + 1;
                weighted(line, key(Integer.toString(digit), false, () -> {
                    if (digits.length() >= 3) return;
                    digits = digits.equals("0") ? Integer.toString(digit) : digits + digit;
                    render();
                }), 6);
            }
            section(content, line, 6);
        }
    }

    private void dartPad() {
        LinearLayout factors = row();
        String[] names = {"Simple", "Double", "Triple"};
        for (int i = 1; i <= 3; i++) {
            int factor = i;
            weighted(factors, key(names[i - 1], multiplier == i, () -> {
                multiplier = factor;
                render();
            }), 5);
        }
        section(content, factors, 10);
        for (int r = 0; r < 4; r++) {
            LinearLayout line = row();
            for (int c = 1; c <= 5; c++) {
                int number = r * 5 + c;
                TextView target = key(Integer.toString(number), false, () -> add(number, multiplier));
                target.setTextSize(18);
                weighted(line, target, 5);
            }
            section(content, line, 5);
        }
        LinearLayout special = row();
        weighted(special, key("Raté", false, () -> add(0, 1)), 5);
        weighted(special, key("Bull 25", false, () -> add(25, 1)), 5);
        weighted(special, key("Bull 50", false, () -> add(25, 2)), 5);
        section(content, special, 5);
    }

    private void add(int number, int factor) {
        ScoreInput.Hit hit = new ScoreInput.Hit(number, factor);
        if (selected >= 0) hits.set(selected, hit);
        else if (hits.size() < 3) hits.add(hit);
        else {
            error("Trois fléchettes saisies. Touche celle à remplacer.");
            return;
        }
        switchMode(false);
    }

    private void remove() {
        if (totalMode && !digits.isEmpty()) digits = digits.substring(0, digits.length() - 1);
        if (!totalMode && !hits.isEmpty()) hits.remove(selected >= 0 ? selected : hits.size() - 1);
        switchMode(totalMode);
    }

    private void error(String reason) {
        message.setTextColor(ALERT);
        message.setText(reason);
        scroll.smoothScrollTo(0, 0);
    }

    private void submit() {
        try {
            ScoreInput input = totalMode ? ScoreInput.parse(digits, false) : ScoreInput.fromHits(hits);
            if (totalMode && input.total == getIntent().getIntExtra("doubleFinish", -1)) {
                error("Indique les fléchettes pour vérifier le dernier double.");
                return;
            }
            setResult(RESULT_OK, new Intent().putExtra("score", input.encoded()));
            finish();
        } catch (IllegalArgumentException invalid) {
            error(invalid.getMessage());
        }
    }
}
