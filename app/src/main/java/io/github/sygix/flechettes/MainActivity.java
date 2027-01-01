package io.github.sygix.flechettes;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 20, 15);
    private static final int SURFACE = Color.rgb(25, 32, 24);
    private static final int RAISED = Color.rgb(34, 43, 32);
    private static final int LINE = Color.rgb(61, 75, 58);
    private static final int TEXT = Color.rgb(243, 247, 239);
    private static final int MUTED = Color.rgb(174, 190, 169);
    private static final int ACCENT = Color.rgb(189, 246, 106);
    private static final int INK = Color.rgb(21, 28, 15);
    private static final int ALERT = Color.rgb(255, 189, 153);
    private static final int MICROPHONE_PERMISSION = 101;
    private static final String PREFERENCES = "darts";
    private static final String SAVED_MATCH = "match";
    private static final String AUTO_VOICE = "autoVoice";
    private static final String VOICE_MODE = "voiceMode";
    private static final String CONFIRM_VOICE = "confirmVoice";
    private static final String INTENT_ASSIST = "intentAssist";

    private final String[] draftNames = new String[4];
    private final List<EditText> nameFields = new ArrayList<>();
    private SharedPreferences preferences;
    private VoiceOutput speaker;
    private LocalVoice listener;
    private IntentAssistant assistant;
    private Match match;
    private Match.Mode draftMode = Match.Mode.X501;
    private int draftCount = 2;
    private boolean draftDoubleOut;
    private boolean autoVoice;
    private boolean voiceMode;
    private boolean confirmVoice;
    private boolean setup;
    private boolean voiceInFlight;
    private LocalVoice.Phase voicePhase;
    private boolean downloadingVoice;
    private int downloadProgress;
    private boolean intentEnabled;
    private boolean downloadingIntent;
    private boolean interpreting;
    private int intentProgress;
    private boolean clarifyRetried;
    private boolean correctingLast;
    private boolean announcing;
    private boolean resumed;
    private ScoreInput pending;
    private String pendingText;
    private boolean pendingReplacement;
    private boolean pendingFromAssistant;
    private String notice;
    private LinearLayout content;
    private LinearLayout entryPanel;
    private TextView voiceIndicator;
    private TextView intentControl;
    private ScrollView scroll;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(0);
        preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE);
        speaker = new VoiceOutput(this);
        listener = new LocalVoice(this);
        assistant = new IntentAssistant(this);
        intentEnabled = assistant.available() && preferences.getBoolean(INTENT_ASSIST, false);
        Arrays.fill(draftNames, "");
        autoVoice = preferences.getBoolean(AUTO_VOICE, true);
        confirmVoice = preferences.getBoolean(CONFIRM_VOICE, false);
        match = loadMatch();
        setup = match == null;
        voiceMode = activeRound() && preferences.getBoolean(VOICE_MODE, autoVoice);
        if (state != null) {
            setup = state.getBoolean("setup") || match == null;
            draftMode = Match.Mode.valueOf(state.getString("draftMode", Match.Mode.X501.name()));
            draftCount = state.getInt("draftCount", 2);
            draftDoubleOut = state.getBoolean("draftDoubleOut");
            voiceMode = state.getBoolean("voiceMode", voiceMode);
            correctingLast = state.getBoolean("correctingLast");
            String[] names = state.getStringArray("draftNames");
            if (names != null) System.arraycopy(names, 0, draftNames, 0, draftNames.length);
            pendingText = state.getString("pendingText");
            notice = state.getString("notice");
            String encoded = state.getString("pending");
            if (encoded != null && match != null) pending = ScoreInput.parse(encoded, match.cricket());
            pendingReplacement = pending != null && match.lastTurn() != null
                    && state.getBoolean("pendingReplacement");
            pendingFromAssistant = pending != null && state.getBoolean("pendingFromAssistant");
        }
        render();
        if (state != null) scroll.post(() -> scroll.scrollTo(0, state.getInt("scroll")));
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        updateScreenAwake();
        if (!setup && entryPanel != null) renderEntry();
        maybeListen();
    }

    @Override
    protected void onPause() {
        resumed = false;
        stopVoiceInteraction();
        assistant.releaseModel();
        updateScreenAwake();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        assistant.close();
        listener.close();
        speaker.close();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) maybeListen();
        else stopListening();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        captureNames();
        state.putBoolean("setup", setup);
        state.putString("draftMode", draftMode.name());
        state.putInt("draftCount", draftCount);
        state.putBoolean("draftDoubleOut", draftDoubleOut);
        state.putStringArray("draftNames", draftNames.clone());
        state.putBoolean("voiceMode", voiceMode);
        state.putBoolean("correctingLast", correctingLast);
        state.putString("pending", pending == null ? null : pending.encoded());
        state.putString("pendingText", pendingText);
        state.putBoolean("pendingReplacement", pendingReplacement);
        state.putBoolean("pendingFromAssistant", pendingFromAssistant);
        state.putString("notice", notice);
        state.putInt("scroll", scroll.getScrollY());
        super.onSaveInstanceState(state);
    }

    private Match loadMatch() {
        String saved = preferences.getString(SAVED_MATCH, null);
        if (saved == null) return null;
        try {
            JSONObject data = new JSONObject(saved);
            JSONArray names = data.getJSONArray("names");
            List<String> players = new ArrayList<>();
            for (int i = 0; i < names.length(); i++) players.add(names.getString(i));
            Match restored = new Match(Match.Mode.valueOf(data.getString("mode")),
                    data.optBoolean("doubleOut"), players);
            JSONArray turns = data.getJSONArray("turns");
            for (int i = 0; i < turns.length(); i++) {
                restored.apply(ScoreInput.parse(turns.getString(i), restored.cricket()));
            }
            return restored;
        } catch (JSONException | IllegalArgumentException invalid) {
            Toast.makeText(this, "La partie sauvegardée n’a pas pu être ouverte.", Toast.LENGTH_LONG).show();
            return null;
        }
    }

    private void saveMatch() {
        try {
            JSONObject data = new JSONObject();
            data.put("mode", match.mode.name());
            data.put("doubleOut", match.doubleOut);
            data.put("names", new JSONArray(match.names));
            JSONArray turns = new JSONArray();
            for (Match.Turn turn : match.turns()) turns.put(turn.input().encoded());
            data.put("turns", turns);
            preferences.edit().putString(SAVED_MATCH, data.toString()).apply();
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void render() {
        nameFields.clear();
        LinearLayout shell = column();
        shell.setBackgroundColor(BACKGROUND);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard));
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout page = column();
        page.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        page.setFocusableInTouchMode(true);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        content = column();
        int maxWidth = Math.min(getResources().getDisplayMetrics().widthPixels, dp(650));
        page.addView(content, new LinearLayout.LayoutParams(maxWidth, -2));
        content.setPadding(dp(20), dp(12), dp(20), dp(26));
        updateScreenAwake();
        if (setup) renderSetup();
        else renderMatch();
        setContentView(shell);
        shell.requestApplyInsets();
        page.requestFocus();
    }

    private void renderSetup() {
        LinearLayout toolbar = row();
        toolbar.addView(text("FLÉCHETTES VOCALES", 13, ACCENT, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (match != null) {
            toolbar.addView(button("Retour", false, () -> {
                setup = false;
                render();
                maybeListen();
            }));
        }
        section(content, toolbar, 0);
        TextView title = text("Nouvelle partie", 38, TEXT, true);
        title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        section(content, title, 13);
        section(content, text("Mode de jeu", 16, TEXT, true), 22);
        LinearLayout modes = row();
        for (Match.Mode mode : Match.Mode.values()) {
            TextView choice = button(mode.label, draftMode == mode, () -> {
                captureNames();
                draftMode = mode;
                if (mode == Match.Mode.CRICKET) draftCount = Math.max(2, draftCount);
                renderSetupChange();
            });
            choice.setSelected(draftMode == mode);
            weighted(modes, choice, 6);
        }
        section(content, modes, 8);

        section(content, text("Joueurs", 16, TEXT, true), 20);
        LinearLayout counts = row();
        for (int count = draftMode == Match.Mode.CRICKET ? 2 : 1; count <= 4; count++) {
            int selected = count;
            TextView choice = button(Integer.toString(count), draftCount == count, () -> {
                captureNames();
                draftCount = selected;
                renderSetupChange();
            });
            choice.setSelected(draftCount == count);
            choice.setContentDescription(count == 1 ? "1 joueur" : count + " joueurs");
            weighted(counts, choice, 6);
        }
        section(content, counts, 8);
        for (int i = 0; i < draftCount; i++) {
            EditText name = field("Joueur " + (i + 1), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            name.setText(draftNames[i]);
            name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(20)});
            nameFields.add(name);
            section(content, name, 7);
        }

        if (draftMode != Match.Mode.CRICKET) {
            CheckBox doubleOut = check("Finir sur un double", draftDoubleOut);
            doubleOut.setOnCheckedChangeListener((view, checked) -> draftDoubleOut = checked);
            section(content, doubleOut, 11);
        }

        CheckBox voice = check("Activer le mode vocal au début de la partie", autoVoice);
        voice.setOnCheckedChangeListener((view, checked) -> {
            autoVoice = checked;
            preferences.edit().putBoolean(AUTO_VOICE, checked).apply();
        });
        section(content, voice, draftMode == Match.Mode.CRICKET ? 11 : 0);
        CheckBox confirm = check("Confirmer chaque volée parlée", confirmVoice);
        confirm.setOnCheckedChangeListener((view, checked) -> {
            confirmVoice = checked;
            preferences.edit().putBoolean(CONFIRM_VOICE, checked).apply();
        });
        section(content, confirm, 0);
        section(content, intentButton(), 8);
        TextView start = button("Commencer la partie", true, this::startMatch);
        section(content, start, 13);
    }

    private void renderSetupChange() {
        int position = scroll.getScrollY();
        hideKeyboard();
        render();
        scroll.post(() -> scroll.scrollTo(0, position));
    }

    private void captureNames() {
        for (int i = 0; i < nameFields.size(); i++) {
            draftNames[i] = nameFields.get(i).getText().toString();
        }
    }

    private void startMatch() {
        stopVoiceInteraction();
        clarifyRetried = false;
        correctingLast = false;
        captureNames();
        hideKeyboard();
        List<String> players = new ArrayList<>();
        for (int i = 0; i < draftCount; i++) {
            String name = draftNames[i].trim();
            players.add(name.isEmpty() ? "Joueur " + (i + 1) : name);
        }
        match = new Match(draftMode, draftDoubleOut, players);
        saveMatch();
        setup = false;
        clearPending();
        notice = null;
        setVoiceMode(autoVoice);
        render();
        maybeListen();
    }

    private void renderMatch() {
        LinearLayout toolbar = row();
        LinearLayout titleBlock = column();
        titleBlock.addView(text("FLÉCHETTES VOCALES", 12, ACCENT, true));
        titleBlock.addView(text(match.mode.label, 32, TEXT, true));
        toolbar.addView(titleBlock, new LinearLayout.LayoutParams(0, -2, 1));
        toolbar.addView(button("Nouvelle", false, this::newMatch));
        section(content, toolbar, 0);
        renderScores();
        LinearLayout scoreTools = row();
        weighted(scoreTools, button("Écouter les scores", false, () -> announce(ScoreSpeech.board(match))), 8);
        weighted(scoreTools, intentButton(), 8);
        section(content, scoreTools, 8);

        entryPanel = panel();
        section(content, entryPanel, 14);
        renderEntry();

        if (match.cricket()) renderCricket();
        renderHistory();
    }

    private void renderScores() {
        for (int first = 0; first < match.names.size(); first += 2) {
            LinearLayout scores = row();
            for (int i = first; i < Math.min(first + 2, match.names.size()); i++) {
                boolean highlighted = match.winner() == i || match.winner() < 0 && match.currentPlayer() == i;
                LinearLayout card = panel();
                card.setBackground(shape(highlighted ? RAISED : SURFACE, 15, highlighted ? ACCENT : LINE));
                TextView name = text(match.names.get(i), 15, highlighted ? ACCENT : MUTED, true);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                card.addView(name);
                TextView score = text(Integer.toString(match.scores[i]), 36, TEXT, true);
                score.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
                card.addView(score);
                card.addView(text(match.cricket() ? "points" : "restants", 12, MUTED, false));
                weighted(scores, card, 8);
            }
            section(content, scores, first == 0 ? 13 : 7);
        }
    }

    private void renderEntry() {
        entryPanel.removeAllViews();
        voiceIndicator = null;
        if (match.winner() >= 0) {
            entryPanel.addView(text("Partie terminée", 13, ACCENT, true));
            section(entryPanel, text(match.names.get(match.winner()) + " remporte la partie", 23, TEXT, true), 4);
            renderNotice();
            renderVoiceStatus();
            return;
        }

        entryPanel.addView(text("TOUR " + match.round(), 12, ACCENT, true));
        section(entryPanel, text(match.names.get(match.currentPlayer()) + " joue", 24, TEXT, true), 4);
        if (!match.cricket()) {
            List<ScoreInput.Hit> checkout = Checkout.route(match.scores[match.currentPlayer()], match.doubleOut);
            if (!checkout.isEmpty()) {
                java.util.StringJoiner targets = new java.util.StringJoiner(" · ");
                for (ScoreInput.Hit hit : checkout) targets.add(hit.encoded());
                section(entryPanel, text("Pour finir  ·  " + targets, 14, ACCENT, true), 5);
            }
        }
        renderNotice();
        renderVoiceStatus();
        if (pending != null) {
            section(entryPanel, text("À confirmer  ·  " + pending.label(), 18, TEXT, true), 8);
            if (pendingFromAssistant || pendingReplacement) {
                String label = pendingReplacement ? "Correction de la dernière volée" : "Proposition de l’IA";
                section(entryPanel, text(label, 13, ACCENT, true), 3);
            }
            if (pendingText != null) {
                section(entryPanel, text("Entendu « " + pendingText + " »", 14, MUTED, false), 3);
            }
            LinearLayout actions = row();
            weighted(actions, button("Valider", true, this::commitPending), 8);
            weighted(actions, voiceButton("Répondre à la voix", false), 8);
            section(entryPanel, actions, 12);
            LinearLayout corrections = row();
            weighted(corrections, button("Corriger", false, this::showManual), 8);
            weighted(corrections, button("Écarter", false, this::discardPending), 8);
            section(entryPanel, corrections, 7);
            return;
        }
        String example = match.cricket() ? "« Trois fois triple 20 » ou « double 16 et bull »"
                : match.doubleOut ? "« Trois fois triple 20 » ou « combien pour finir ? »"
                : "« J’ai fait trois fois triple 20 »";
        section(entryPanel, text(example, 14, MUTED, false), 6);
        section(entryPanel, text("Tu peux aussi demander « On en est où ? »", 13, MUTED, false), 4);
        LinearLayout actions = row();
        TextView mic = voiceButton("Parler", true);
        weighted(actions, mic, 8);
        weighted(actions, button("Saisir", false, this::showManual), 8);
        section(entryPanel, actions, 12);
    }

    private TextView voiceButton(String label, boolean primary) {
        if (voiceMode && voiceAvailable()) return button("Pause vocale", false, this::pauseVoice);
        if (downloadingVoice) {
            TextView waiting = button("Téléchargement…", false, () -> {});
            waiting.setEnabled(false);
            return waiting;
        }
        TextView mic = button(listener.available() ? label : "Activer la voix", primary, this::requestVoice);
        if (primary) {
            mic.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
            mic.setCompoundDrawablePadding(dp(7));
        }
        return mic;
    }

    private void renderVoiceStatus() {
        String status;
        if (downloadingVoice) {
            status = downloadStatus();
        } else if (interpreting) {
            status = "Interprétation IA locale…";
        } else if (voiceInFlight) {
            status = switch (voicePhase) {
                case LOADING -> "Préparation de Whisper…";
                case LISTENING -> "Mode vocal continu · à l’écoute";
                case TRANSCRIBING -> "Transcription sur le téléphone…";
            };
        } else if (voiceMode && voiceAvailable()) {
            status = announcing ? "Annonce des scores…" : "Mode vocal continu";
        } else {
            return;
        }
        voiceIndicator = text(status, 14, ACCENT, true);
        if (!downloadingVoice) voiceIndicator.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        section(entryPanel, voiceIndicator, 7);
    }

    private String downloadStatus() {
        return "Téléchargement du modèle · " + downloadProgress + " %";
    }

    private TextView intentButton() {
        intentControl = button(intentLabel(), false, this::showIntentOptions);
        return intentControl;
    }

    private String intentLabel() {
        if (downloadingIntent) return "IA locale · " + intentProgress + " %";
        return intentEnabled ? "IA locale activée" : "IA locale";
    }

    private void refreshIntentControl() {
        if (intentControl != null) intentControl.setText(intentLabel());
    }

    private void showIntentOptions() {
        stopVoiceInteraction();
        if (!setup) renderEntry();
        AlertDialog.Builder options = new AlertDialog.Builder(this).setTitle("Compréhension IA locale");
        if (!assistant.supported()) {
            options.setMessage("Cette option requiert un téléphone Android 64 bits. Le mode vocal rapide est disponible.")
                    .setPositiveButton("Fermer", null);
        } else {
            options.setMessage("Qwen aide à interpréter les phrases de jeu non comprises par le mode rapide. "
                    + "Le modèle est local et peut prendre quelques secondes. Télécharger environ 491 Mo à la première activation.");
            options.setNegativeButton("Fermer", null);
            if (downloadingIntent) {
                options.setPositiveButton("Arrêter le téléchargement", (dialog, which) -> {
                    assistant.cancelDownload();
                    downloadingIntent = false;
                    refreshIntentControl();
                });
            } else if (intentEnabled) {
                options.setPositiveButton("Désactiver", (dialog, which) -> setIntentEnabled(false));
            } else if (assistant.available()) {
                options.setPositiveButton("Activer", (dialog, which) -> setIntentEnabled(true));
            } else {
                options.setPositiveButton("Télécharger et activer", (dialog, which) -> downloadIntent());
            }
        }
        AlertDialog dialog = options.create();
        dialog.setOnDismissListener(ignored -> maybeListen());
        dialog.show();
    }

    private void setIntentEnabled(boolean enabled) {
        intentEnabled = enabled;
        preferences.edit().putBoolean(INTENT_ASSIST, enabled).apply();
        if (!enabled) assistant.releaseModel();
        refreshIntentControl();
    }

    private void downloadIntent() {
        downloadingIntent = true;
        intentProgress = 0;
        refreshIntentControl();
        assistant.download(percent -> {
            intentProgress = percent;
            refreshIntentControl();
        }, success -> {
            downloadingIntent = false;
            if (success) setIntentEnabled(true);
            refreshIntentControl();
            if (resumed) {
                String message = success ? "Compréhension IA activée."
                        : "Téléchargement de l’IA interrompu. Vérifie la connexion et l’espace disponible.";
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderNotice() {
        if (notice == null) return;
        TextView status = text(notice, 14, ALERT, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        section(entryPanel, status, 7);
    }

    private void renderCricket() {
        section(content, text("Tableau du Cricket", 20, TEXT, true), 22);
        int playerWidth = dp(match.names.size() <= 2 ? 110 : 99);
        LinearLayout table = table(content);
        LinearLayout header = tableRow(table);
        tableCell(header, "Cible", dp(68), true, MUTED);
        for (String name : match.names) tableCell(header, name, playerWidth, true, MUTED);
        for (int target = 0; target < Match.CRICKET_TARGETS.length; target++) {
            LinearLayout positions = tableRow(table);
            int value = Match.CRICKET_TARGETS[target];
            tableCell(positions, value == 25 ? "Bull" : Integer.toString(value), dp(68), true, TEXT);
            for (int player = 0; player < match.names.size(); player++) {
                int marks = match.marks[player][target];
                TextView cell = tableCell(positions, marks == 0 ? "—" : marks + "/3",
                        playerWidth, marks == 3, marks == 3 ? ACCENT : MUTED);
                cell.setContentDescription(match.names.get(player) + ", " + (value == 25 ? "bull" : value)
                        + ", " + marks + " marques sur 3");
            }
        }
    }

    private void renderHistory() {
        LinearLayout heading = row();
        heading.addView(text("Historique des tours", 20, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        List<Match.Turn> turns = match.turns();
        if (!turns.isEmpty()) heading.addView(button("Annuler", false, this::undo));
        section(content, heading, 17);
        if (turns.isEmpty()) {
            section(content, text("Les scores apparaîtront ici après la première volée.", 14, MUTED, false), 7);
            return;
        }
        LinearLayout table = table(content);
        LinearLayout headers = tableRow(table);
        tableCell(headers, "Tour", dp(60), true, MUTED);
        for (String name : match.names) tableCell(headers, name, dp(112), true, MUTED);

        int players = match.names.size();
        for (int offset = (turns.size() - 1) / players * players; offset >= 0; offset -= players) {
            LinearLayout round = tableRow(table);
            tableCell(round, Integer.toString(turns.get(offset).round()), dp(60), true, TEXT);
            for (int player = 0; player < players; player++) {
                int index = offset + player;
                if (index >= turns.size()) {
                    tableCell(round, "—", dp(112), false, MUTED);
                    continue;
                }
                Match.Turn turn = turns.get(index);
                String label = match.cricket() ? "+" + turn.scored() + " pts · " + turn.marksAdded() + " m."
                        : turn.bust() ? "Bust · " + turn.scoreAfter() : turn.scored() + " → " + turn.scoreAfter();
                TextView cell = tableCell(round, label, dp(112), false, turn.bust() ? ALERT : TEXT);
                cell.setContentDescription(match.names.get(player) + ", " + label);
                cell.setOnClickListener(v -> showTurn(turn));
            }
        }
        section(content, text(match.cricket() ? "Points gagnés et marques ajoutées par volée."
                : "Points joués puis score restant après la volée.", 13, MUTED, false), 8);
    }

    private void showTurn(Match.Turn turn) {
        if (voiceInFlight || interpreting) {
            stopVoiceInteraction();
            renderEntry();
        }
        String description = turn.bust() ? "Bust. " + turn.scoreAfter() + " restants."
                : match.cricket() ? turn.scored() + " point(s), " + turn.marksAdded() + " marque(s)."
                : turn.scored() + " point(s), " + turn.scoreAfter() + " restants.";
        new AlertDialog.Builder(this)
                .setTitle(match.names.get(turn.player()) + " · tour " + turn.round())
                .setMessage(turn.input().label() + "\n\n" + description)
                .setPositiveButton("Fermer", null)
                .show();
    }

    private void newMatch() {
        stopVoiceInteraction();
        renderEntry();
        if (match.winner() < 0 && !match.turns().isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Commencer une nouvelle partie ?")
                    .setMessage("La nouvelle partie remplacera l’historique de la partie en cours.")
                    .setNegativeButton("Retour", null)
                    .setPositiveButton("Continuer", (dialog, which) -> openSetup())
                    .show();
        } else {
            openSetup();
        }
    }

    private void openSetup() {
        draftMode = match.mode;
        draftCount = match.names.size();
        draftDoubleOut = match.doubleOut;
        Arrays.fill(draftNames, "");
        for (int i = 0; i < draftCount; i++) draftNames[i] = match.names.get(i);
        setup = true;
        render();
    }

    private void undo() {
        stopVoiceInteraction();
        renderEntry();
        new AlertDialog.Builder(this)
                .setTitle("Annuler la dernière volée ?")
                .setNegativeButton("Garder", null)
                .setPositiveButton("Annuler la volée", (dialog, which) -> undoLastTurn())
                .show();
    }

    private boolean activeRound() {
        return !setup && match != null && match.winner() < 0;
    }

    private boolean canListen() {
        return activeRound() && !voiceInFlight;
    }

    private boolean hasMicrophonePermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean voiceAvailable() {
        return listener.available() && hasMicrophonePermission();
    }

    private boolean readyToLaunchVoice() {
        return voiceMode && resumed && hasWindowFocus() && !announcing && !interpreting && canListen() && voiceAvailable();
    }

    private void setVoiceMode(boolean enabled) {
        voiceMode = enabled;
        preferences.edit().putBoolean(VOICE_MODE, enabled).apply();
        updateScreenAwake();
    }

    private void updateScreenAwake() {
        int flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (resumed && voiceMode && activeRound() && voiceAvailable()) getWindow().addFlags(flag);
        else getWindow().clearFlags(flag);
    }

    private void maybeListen() {
        if (readyToLaunchVoice()) {
            content.post(() -> {
                if (readyToLaunchVoice()) startListening();
            });
        }
    }

    private void stopListening() {
        if (voiceInFlight) listener.cancel();
        voiceInFlight = false;
    }

    private void stopVoiceInteraction() {
        if (interpreting) {
            interpreting = false;
            assistant.cancel();
        }
        if (announcing) {
            announcing = false;
            speaker.cancel();
        }
        stopListening();
    }

    private void pauseVoice() {
        setVoiceMode(false);
        stopVoiceInteraction();
        showNotice("Mode vocal en pause.");
    }

    private void announce(String message) {
        stopVoiceInteraction();
        announcing = true;
        if (!setup) renderEntry();
        speaker.say(message, spoken -> {
            announcing = false;
            if (!spoken) {
                Toast.makeText(this, "La synthèse vocale en français est indisponible.", Toast.LENGTH_SHORT).show();
            }
            if (!setup) renderEntry();
            maybeListen();
        });
    }

    private void requestVoice() {
        if (!canListen() || downloadingVoice) return;
        stopVoiceInteraction();
        clarifyRetried = false;
        if (!listener.available()) {
            new AlertDialog.Builder(this)
                    .setTitle("Activer la voix locale")
                    .setMessage("Téléchargement unique d’environ 61 Mo. Ensuite, Whisper transcrit sur cet appareil, sans envoyer l’audio.")
                    .setNegativeButton("Plus tard", null)
                    .setPositiveButton("Télécharger", (dialog, which) -> downloadVoice())
                    .show();
        } else if (!hasMicrophonePermission()) {
            requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MICROPHONE_PERMISSION);
        } else {
            setVoiceMode(true);
            showNotice(null);
            maybeListen();
        }
    }

    private void downloadVoice() {
        downloadingVoice = true;
        downloadProgress = 0;
        showNotice(null);
        listener.download(percent -> {
            downloadProgress = percent;
            if (!setup && voiceIndicator != null) voiceIndicator.setText(downloadStatus());
        }, success -> {
            downloadingVoice = false;
            if (setup) return;
            showNotice(success ? "La voix locale est prête." : "Le téléchargement a échoué. Tu peux réessayer.");
            if (success && resumed && hasWindowFocus()) requestVoice();
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != MICROPHONE_PERMISSION || !canListen()) return;
        if (hasMicrophonePermission()) {
            setVoiceMode(true);
            showNotice(null);
            maybeListen();
        } else {
            setVoiceMode(false);
            showNotice("Autorise le micro dans les paramètres Android pour parler. La saisie au clavier est disponible.");
        }
    }

    private void startListening() {
        voiceInFlight = true;
        voicePhase = LocalVoice.Phase.LOADING;
        renderEntry();
        listener.listen(match.cricket(), String.join(", ", match.names), new LocalVoice.Listener() {
            @Override
            public void onPhase(LocalVoice.Phase phase) {
                voicePhase = phase;
                renderEntry();
            }

            @Override
            public void onText(String transcript, String alternate) {
                voiceInFlight = false;
                acceptTranscript(transcript, alternate);
            }

            @Override
            public void onError(String message) {
                voiceInFlight = false;
                setVoiceMode(false);
                showNotice(message);
            }
        });
    }

    void acceptTranscript(String transcript) {
        acceptTranscript(transcript, "");
    }

    void acceptTranscript(String transcript, String alternate) {
        if (!canListen()) return;
        if (transcript.isEmpty() && alternate.isEmpty()) {
            renderEntry();
            maybeListen();
            return;
        }
        VoiceCommand command = NaturalVoice.command(transcript);
        if (command != VoiceCommand.NONE) {
            clarifyRetried = false;
            handleCommand(command);
        } else {
            proposeFromSpeech(transcript, alternate);
        }
    }

    private void handleCommand(VoiceCommand command) {
        switch (command) {
            case SCORES -> announce(ScoreSpeech.board(match));
            case FINISH -> announce(ScoreSpeech.finish(match));
            case STOP -> pauseVoice();
            case UNDO -> undoLastTurn();
            case CONFIRM -> {
                if (pending == null) {
                    showNotice("Les volées déjà annoncées sont comptées.");
                    maybeListen();
                } else {
                    commitPending();
                }
            }
            case CORRECT -> {
                if (pending != null) {
                    boolean replacement = pendingReplacement;
                    discardPending();
                    correctingLast = replacement;
                    announce(replacement ? "Quel était le score de la dernière volée ?"
                            : "Quel score veux-tu compter ?");
                } else {
                    correctingLast = match.lastTurn() != null;
                    announce(correctingLast ? "Quel était le score de la dernière volée ?"
                            : "Quel score veux-tu compter ?");
                }
            }
            case REPEAT -> {
                Match.Turn last = match.lastTurn();
                if (pending != null) announce(ScoreSpeech.proposed(pendingMatch(), pending));
                else if (last != null) announce(ScoreSpeech.recorded(match, last));
                else announce(ScoreSpeech.finish(match));
            }
            case NONE -> { }
        }
    }

    private void undoLastTurn() {
        if (match.lastTurn() == null) {
            showNotice("Aucune volée à annuler.");
            maybeListen();
            return;
        }
        match.undo();
        saveMatch();
        clearPending();
        notice = "Dernière volée annulée.";
        render();
        announce("Dernière volée annulée. " + ScoreSpeech.finish(match));
    }

    private void proposeFromSpeech(String transcript, String alternate) {
        boolean cricket = match.cricket();
        boolean replacement = pendingReplacement || (pending == null && match.lastTurn() != null
                && (correctingLast || NaturalVoice.correctsPrevious(transcript)
                    || NaturalVoice.correctsPrevious(alternate)));
        int player = replacement ? match.lastTurn().player() : match.currentPlayer();
        String expected = match.names.get(player);
        boolean confirm = confirmVoice || pending != null || !voiceMode;
        for (String phrase : new String[]{transcript, alternate}) {
            String name = NaturalVoice.player(phrase);
            if (name == null || name.equals(ScoreInput.normalize(expected))) continue;
            for (String other : match.names) {
                if (name.equals(ScoreInput.normalize(other))) {
                    unclearSpeech(phrase, "La volée attendue est celle de " + expected + ".");
                    return;
                }
            }
            // A name can be misheard. Never silently assign it to another player.
            confirm = true;
        }

        ScoreInput score = NaturalVoice.tryScore(transcript, cricket);
        ScoreInput retry = alternate.isEmpty() ? null : NaturalVoice.tryScore(alternate, cricket);
        if (score == null && retry == null) {
            VoiceCommand command = NaturalVoice.command(alternate);
            if (command == VoiceCommand.SCORES || command == VoiceCommand.FINISH
                    || command == VoiceCommand.REPEAT || command == VoiceCommand.STOP) {
                handleCommand(command);
                return;
            }
        }
        if (retry != null && (score == null || retry.hits.size() != score.hits.size())) {
            // A shorter reading must not discard darts from the longer list.
            if (score == null || retry.hits.size() > score.hits.size()) {
                score = retry;
                transcript = alternate;
            }
            confirm = true;
        }
        boolean conflict = retry != null && retry.hits.size() == score.hits.size()
                && !retry.encoded().equals(score.encoded());
        if (score == null || conflict) {
            String message = "Je n’ai pas compris. Répète la volée.";
            // The beam decoder is the stronger reading for an uncertain number.
            String preferred = alternate.isEmpty() ? transcript : alternate;
            String fallback = alternate.isEmpty() ? "" : transcript;
            VoiceInterpretation.Request request = intentEnabled && assistant.available() && !downloadingIntent
                    ? VoiceInterpretation.prepare(preferred, fallback, cricket) : null;
            if (request != null) {
                String heard = alternate.isEmpty() || alternate.equals(transcript) ? transcript
                        : transcript.isEmpty() ? alternate : transcript + " / " + alternate;
                interpretSpeech(heard, message, request);
                return;
            }
            if (score == null) {
                unclearSpeech(transcript.isEmpty() ? alternate : transcript, message);
                return;
            }
            score = retry;
            transcript = alternate;
            confirm = true;
        }

        try {
            if (confirm || (!alternate.isEmpty() && retry == null)) {
                showProposal(score, transcript, replacement, false);
            } else if (replacement) {
                Match corrected = match.beforeLastTurn();
                Match.Turn turn = corrected.apply(score);
                match = corrected;
                recorded(turn, true);
            } else {
                recorded(match.apply(score), false);
            }
        } catch (IllegalArgumentException invalid) {
            unclearSpeech(transcript, invalid.getMessage());
        }
    }

    private void interpretSpeech(String transcript, String defaultMessage, VoiceInterpretation.Request request) {
        interpreting = true;
        renderEntry();
        assistant.resolve(request, match.cricket(), proposal -> {
            interpreting = false;
            if (!activeRound()) return;
            if (proposal == null) {
                unclearSpeech(transcript, defaultMessage);
                return;
            }
            try {
                applyInterpretation(transcript, proposal);
            } catch (IllegalArgumentException invalid) {
                unclearSpeech(transcript, invalid.getMessage());
            }
        });
    }

    void applyInterpretation(String transcript, VoiceInterpretation.Proposal proposal) {
        switch (proposal.action()) {
            case TABLE -> handleCommand(VoiceCommand.SCORES);
            case FINISH -> handleCommand(VoiceCommand.FINISH);
            case SCORE, REPLACE -> {
                boolean replacement = proposal.action() == VoiceInterpretation.Action.REPLACE
                        || pendingReplacement || correctingLast
                        || (pending == null && match.lastTurn() != null && NaturalVoice.correctsPrevious(transcript));
                showProposal(proposal.score(), transcript, replacement, true);
            }
        }
    }

    private void showProposal(ScoreInput score, String transcript, boolean replacement, boolean fromAssistant) {
        Match target = replacement ? match.beforeLastTurn() : match;
        target.validate(score);
        pending = score;
        pendingText = transcript;
        pendingReplacement = replacement;
        pendingFromAssistant = fromAssistant;
        clarifyRetried = false;
        notice = null;
        announce(ScoreSpeech.proposed(target, pending));
    }

    private void unclearSpeech(String transcript, String message) {
        showNotice("Entendu « " + transcript + " ». " + message);
        if (!clarifyRetried) {
            clarifyRetried = true;
            announce(message);
        } else {
            maybeListen();
        }
    }

    private void showNotice(String message) {
        notice = message;
        renderEntry();
    }

    private void discardPending() {
        stopVoiceInteraction();
        clearPending();
        showNotice(null);
        maybeListen();
    }

    private ScoreInput checkedInput(String input) {
        ScoreInput parsed = ScoreInput.parse(input, match.cricket());
        pendingMatch().validate(parsed);
        return parsed;
    }

    private void showManual() {
        if (match.winner() >= 0) return;
        stopVoiceInteraction();
        LinearLayout body = column();
        body.setPadding(dp(22), dp(10), dp(22), 0);
        EditText manual = field(match.cricket() ? "T20 D16 B" : "60 ou T20 D16", InputType.TYPE_CLASS_TEXT);
        if (pending != null) {
            manual.setText(pending.encoded());
            manual.selectAll();
        }
        body.addView(manual, new LinearLayout.LayoutParams(-1, -2));
        section(body, text("S = simple, D = double, T = triple, B = bull, DB = double bull, 0 = raté.",
                14, MUTED, false), 10);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Saisir une volée")
                .setView(body)
                .setNegativeButton("Retour", null)
                .setPositiveButton("Vérifier", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                try {
                    pending = checkedInput(manual.getText().toString());
                    pendingText = null;
                    pendingFromAssistant = false;
                    notice = null;
                    dialog.dismiss();
                    announce(ScoreSpeech.proposed(pendingMatch(), pending));
                } catch (IllegalArgumentException invalid) {
                    manual.setError(invalid.getMessage());
                }
            });
            manual.requestFocus();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
        });
        dialog.setOnDismissListener(ignored -> maybeListen());
        dialog.show();
    }

    private void commitPending() {
        if (pending == null) return;
        Match target = pendingMatch();
        Match.Turn turn = target.apply(pending);
        boolean corrected = pendingReplacement;
        match = target;
        recorded(turn, corrected);
    }

    private Match pendingMatch() {
        return pendingReplacement ? match.beforeLastTurn() : match;
    }

    private void clearPending() {
        pending = null;
        pendingText = null;
        pendingReplacement = false;
        pendingFromAssistant = false;
        clarifyRetried = false;
        correctingLast = false;
    }

    private void recorded(Match.Turn turn, boolean corrected) {
        saveMatch();
        clearPending();
        notice = corrected ? "Dernière volée corrigée."
                : turn.bust() ? "Bust pour " + match.names.get(turn.player()) + "." : null;
        if (match.winner() >= 0) setVoiceMode(false);
        render();
        String result = ScoreSpeech.recorded(match, turn);
        announce(corrected ? "Correction. " + result : result);
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        InputMethodManager input = getSystemService(InputMethodManager.class);
        if (input != null) input.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private LinearLayout table(LinearLayout parent) {
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setFillViewport(true);
        horizontal.setBackground(shape(SURFACE, 14, LINE));
        LinearLayout table = column();
        horizontal.addView(table, new HorizontalScrollView.LayoutParams(-2, -2));
        section(parent, horizontal, 8);
        return table;
    }

    private LinearLayout tableRow(LinearLayout table) {
        if (table.getChildCount() != 0) {
            View rule = new View(this);
            rule.setBackgroundColor(LINE);
            table.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        LinearLayout line = row();
        table.addView(line, new LinearLayout.LayoutParams(-1, -2));
        return line;
    }

    private TextView tableCell(LinearLayout row, String label, int width, boolean bold, int color) {
        TextView cell = text(label, 14, color, bold);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.setMinHeight(dp(44));
        cell.setPadding(dp(10), dp(5), dp(4), dp(5));
        cell.setMaxLines(2);
        cell.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(cell, new LinearLayout.LayoutParams(width, -2,
                row.getChildCount() == 0 ? 0 : 1));
        return cell;
    }

    private EditText field(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setTextSize(16);
        field.setInputType(inputType);
        field.setPadding(dp(13), dp(9), dp(13), dp(9));
        field.setMinHeight(dp(47));
        field.setBackground(shape(SURFACE, 10, LINE));
        return field;
    }

    private CheckBox check(String label, boolean checked) {
        CheckBox check = new CheckBox(this);
        check.setText(label);
        check.setTextColor(TEXT);
        check.setTextSize(14);
        check.setMinHeight(dp(46));
        check.setChecked(checked);
        return check;
    }

    private TextView button(String label, boolean primary, Runnable click) {
        TextView view = text(label, 15, primary ? INK : TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setPadding(dp(13), dp(8), dp(13), dp(8));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                shape(primary ? ACCENT : RAISED, 12, primary ? ACCENT : LINE), null));
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        view.setOnClickListener(button -> click.run());
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return label;
    }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout panel() {
        LinearLayout panel = column();
        panel.setBackground(shape(SURFACE, 15, LINE));
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        return panel;
    }

    private void section(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
        bounds.topMargin = dp(margin);
        parent.addView(child, bounds);
    }

    private void weighted(LinearLayout row, View child, int gap) {
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) bounds.setMarginStart(dp(gap));
        row.addView(child, bounds);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
