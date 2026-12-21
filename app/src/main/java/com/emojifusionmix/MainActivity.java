package com.emojifusionmix;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.provider.MediaStore;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(18, 13, 32);
    private static final int SURFACE = Color.rgb(34, 26, 53);
    private static final int TEXT_PRIMARY = Color.rgb(250, 247, 255);
    private static final int TEXT_MUTED = Color.rgb(183, 170, 205);
    private static final int ACCENT = Color.rgb(202, 177, 255);
    private static final int PAGE_SIZE = 112;
    private static final int EXPORT_REQUEST_CODE = 4012;
    private static final String ALL_GROUPS = "Todos";
    private static final String PREFERENCES_NAME = "emoji_fusion_mix";
    private static final String SAVED_FUSIONS_KEY = "saved_fusions";

    private static final String[] GROUPS = {
            ALL_GROUPS,
            "Smileys & Emotion",
            "People & Body",
            "Animals & Nature",
            "Food & Drink",
            "Travel & Places",
            "Activities",
            "Objects",
            "Symbols",
            "Flags"
    };

    private final List<EmojiItem> catalog = new ArrayList<>();
    private final List<EmojiItem> selected = new ArrayList<>();
    private final List<EmojiItem> visible = new ArrayList<>();
    private final Set<String> kitchenPairKeys = new HashSet<>();

    private Typeface emojiTypeface;
    private LinearLayout selectedSlots;
    private LinearLayout categoryRow;
    private GridView emojiGrid;
    private TextView createFusionButton;
    private TextView saveFusionButton;
    private TextView exportPngButton;
    private TextView collectionButton;
    private TextView resultTitle;
    private TextView selectionHint;
    private TextView loadMoreButton;
    private EditText searchField;
    private FusionView fusionView;
    private EmojiAdapter emojiAdapter;
    private String activeGroup = ALL_GROUPS;
    private List<EmojiItem> generatedFusion;
    private Bitmap pendingExportBitmap;
    private int visibleLimit = PAGE_SIZE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        enterImmersiveMode();

        try {
            emojiTypeface = Typeface.createFromAsset(getAssets(), "NotoColorEmoji.ttf");
            loadEmojiCatalog();
            loadKitchenPairMap();
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("Não foi possível carregar os emojis offline.", error);
        }

        setContentView(createScreen());
        refreshSelection();
        refreshCategories();
        refreshEmojiGrid();
        refreshCollectionButton();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enterImmersiveMode();
        }
    }

    @Override
    protected void onDestroy() {
        if (pendingExportBitmap != null) {
            pendingExportBitmap.recycle();
            pendingExportBitmap = null;
        }
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        refreshEmojiGrid();
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    private void loadEmojiCatalog() throws IOException, JSONException {
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("emojis.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
        }

        JSONArray entries = new JSONArray(json.toString());
        for (int i = 0; i < entries.length(); i++) {
            JSONArray entry = entries.getJSONArray(i);
            catalog.add(new EmojiItem(entry.getString(0), entry.getString(1), entry.getString(2)));
        }
    }

    private void loadKitchenPairMap() throws IOException, JSONException {
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("emoji-kitchen-pairs.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
        }

        JSONArray pairs = new JSONArray(json.toString());
        for (int i = 0; i < pairs.length(); i++) {
            JSONArray pair = pairs.getJSONArray(i);
            kitchenPairKeys.add(canonicalPairKey(
                    normalizeHexSequence(pair.getString(0)),
                    normalizeHexSequence(pair.getString(1))));
        }
    }

    private String normalizeHexSequence(String sequence) {
        StringBuilder normalized = new StringBuilder();
        for (String token : sequence.split("-")) {
            String hex = token.startsWith("u") || token.startsWith("U")
                    ? token.substring(1) : token;
            int codePoint = Integer.parseInt(hex, 16);
            if (codePoint == 0xfe0e || codePoint == 0xfe0f) {
                continue;
            }
            if (normalized.length() > 0) {
                normalized.append('-');
            }
            normalized.append(Integer.toHexString(codePoint));
        }
        return normalized.toString();
    }

    private String emojiCodepointSequence(String emoji) {
        StringBuilder sequence = new StringBuilder();
        emoji.codePoints().filter(codePoint -> codePoint != 0xfe0e && codePoint != 0xfe0f)
                .forEach(codePoint -> {
                    if (sequence.length() > 0) {
                        sequence.append('-');
                    }
                    sequence.append(Integer.toHexString(codePoint));
                });
        return sequence.toString();
    }

    private String canonicalPairKey(String first, String second) {
        return first.compareTo(second) <= 0
                ? first + "|" + second
                : second + "|" + first;
    }

    private int mappedPairCount(List<EmojiItem> items) {
        int count = 0;
        for (int i = 0; i < items.size(); i++) {
            String first = emojiCodepointSequence(items.get(i).emoji);
            for (int j = i + 1; j < items.size(); j++) {
                String second = emojiCodepointSequence(items.get(j).emoji);
                if (kitchenPairKeys.contains(canonicalPairKey(first, second))) {
                    count++;
                }
            }
        }
        return count;
    }

    private View createScreen() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(BACKGROUND);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(28), dp(20), dp(30));
        scrollView.addView(content);

        TextView eyebrow = text("JOGO OFFLINE  •  EMOJI 18.0", 11, ACCENT, true);
        eyebrow.setLetterSpacing(0.08f);
        content.addView(eyebrow);

        TextView title = text("Emoji Fusion Mix", 30, TEXT_PRIMARY, true);
        title.setPadding(0, dp(7), 0, 0);
        content.addView(title);

        TextView subtitle = text("Escolha de 2 a 4 emojis e toque em Fazer fusão.", 14, TEXT_MUTED, false);
        subtitle.setPadding(0, dp(5), 0, dp(20));
        content.addView(subtitle);

        content.addView(sectionTitle("Sua mistura", "ESCOLHA ATÉ 4"));
        selectedSlots = new LinearLayout(this);
        selectedSlots.setGravity(Gravity.CENTER_VERTICAL);
        selectedSlots.setPadding(0, dp(12), 0, dp(4));
        content.addView(selectedSlots);

        selectionHint = text("Selecione de 2 a 4 emojis para criar uma fusão.", 12, TEXT_MUTED, false);
        selectionHint.setPadding(0, dp(4), 0, dp(12));
        content.addView(selectionHint);

        createFusionButton = actionButton("Fazer fusão", ACCENT, BACKGROUND);
        createFusionButton.setOnClickListener(view -> createFusion());
        LinearLayout.LayoutParams createParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        createParams.bottomMargin = dp(12);
        content.addView(createFusionButton, createParams);

        FrameLayout previewCard = new FrameLayout(this);
        previewCard.setBackground(rounded(SURFACE, dp(22)));
        previewCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        fusionView = new FusionView(this);
        previewCard.addView(fusionView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(220)));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.bottomMargin = dp(12);
        content.addView(previewCard, previewParams);

        resultTitle = text("Sua criação aparecerá aqui", 13, TEXT_MUTED, true);
        resultTitle.setGravity(Gravity.CENTER);
        resultTitle.setPadding(0, dp(10), 0, dp(12));
        content.addView(resultTitle);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        saveFusionButton = actionButton("Salvar fusão", ACCENT, BACKGROUND);
        saveFusionButton.setOnClickListener(view -> saveFusion());
        actions.addView(saveFusionButton, new LinearLayout.LayoutParams(0, dp(50), 1f));

        exportPngButton = actionButton("Exportar PNG", SURFACE, TEXT_PRIMARY);
        LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(0, dp(50), 1f);
        exportParams.leftMargin = dp(10);
        actions.addView(exportPngButton, exportParams);
        exportPngButton.setOnClickListener(view -> exportFusionPng());
        content.addView(actions);

        LinearLayout secondaryActions = new LinearLayout(this);
        secondaryActions.setGravity(Gravity.CENTER_VERTICAL);
        secondaryActions.setPadding(0, dp(6), 0, dp(10));
        collectionButton = text("Minha coleção · 0", 12, ACCENT, true);
        collectionButton.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        collectionButton.setOnClickListener(view -> showCollection());
        secondaryActions.addView(collectionButton, new LinearLayout.LayoutParams(0, dp(38), 1f));
        TextView clearButton = text("Limpar seleção", 12, TEXT_MUTED, false);
        clearButton.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        clearButton.setOnClickListener(view -> clearSelection());
        secondaryActions.addView(clearButton, new LinearLayout.LayoutParams(0, dp(38), 1f));
        content.addView(secondaryActions);

        content.addView(sectionTitle("Escolha seus emojis", "3.963 NO CATÁLOGO"));
        searchField = new EditText(this);
        searchField.setSingleLine(true);
        searchField.setTextSize(14);
        searchField.setTextColor(TEXT_PRIMARY);
        searchField.setHintTextColor(TEXT_MUTED);
        searchField.setHint("Buscar pelo nome (ex.: heart, cat...)");
        searchField.setPadding(dp(14), 0, dp(14), 0);
        searchField.setBackground(rounded(SURFACE, dp(14)));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        searchParams.topMargin = dp(12);
        content.addView(searchField, searchParams);

        HorizontalScrollView categoriesScroll = new HorizontalScrollView(this);
        categoriesScroll.setHorizontalScrollBarEnabled(false);
        categoriesScroll.setPadding(0, dp(10), 0, dp(4));
        categoryRow = new LinearLayout(this);
        categoryRow.setOrientation(LinearLayout.HORIZONTAL);
        categoriesScroll.addView(categoryRow);
        content.addView(categoriesScroll);

        emojiGrid = new GridView(this);
        emojiGrid.setNumColumns(Math.max(4, getResources().getDisplayMetrics().widthPixels / dp(54)));
        emojiGrid.setColumnWidth(dp(50));
        emojiGrid.setHorizontalSpacing(dp(4));
        emojiGrid.setVerticalSpacing(dp(4));
        emojiGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        emojiGrid.setSelector(android.R.color.transparent);
        emojiGrid.setFocusable(false);
        emojiGrid.setNestedScrollingEnabled(false);
        emojiAdapter = new EmojiAdapter();
        emojiGrid.setAdapter(emojiAdapter);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(400));
        gridParams.topMargin = dp(8);
        content.addView(emojiGrid, gridParams);

        loadMoreButton = text("Carregar mais emojis", 13, ACCENT, true);
        loadMoreButton.setGravity(Gravity.CENTER);
        loadMoreButton.setPadding(0, dp(14), 0, dp(20));
        loadMoreButton.setOnClickListener(view -> {
            visibleLimit += PAGE_SIZE;
            refreshEmojiGrid();
        });
        content.addView(loadMoreButton);

        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                visibleLimit = PAGE_SIZE;
                refreshEmojiGrid();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });

        return scrollView;
    }

    private View sectionTitle(String title, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView heading = text(title, 18, TEXT_PRIMARY, true);
        row.addView(heading, new LinearLayout.LayoutParams(0, dp(28), 1f));

        TextView caption = text(detail, 10, TEXT_MUTED, true);
        caption.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        row.addView(caption);
        return row;
    }

    private void refreshSelection() {
        if (selectedSlots == null) {
            return;
        }
        selectedSlots.removeAllViews();
        for (int i = 0; i < 4; i++) {
            LinearLayout.LayoutParams slotParams = new LinearLayout.LayoutParams(dp(64), dp(64));
            if (i > 0) {
                slotParams.leftMargin = dp(8);
            }
            if (i < selected.size()) {
                EmojiItem item = selected.get(i);
                TextView slot = text(item.emoji + "  ×", 21, TEXT_PRIMARY, false);
                slot.setTypeface(emojiTypeface);
                slot.setGravity(Gravity.CENTER);
                slot.setContentDescription("Remover " + item.name);
                slot.setBackground(rounded(SURFACE, dp(18)));
                slot.setOnClickListener(view -> toggleEmoji(item));
                selectedSlots.addView(slot, slotParams);
            } else {
                TextView slot = text("＋", 20, TEXT_MUTED, false);
                slot.setGravity(Gravity.CENTER);
                slot.setBackground(rounded(Color.rgb(27, 21, 42), dp(18)));
                selectedSlots.addView(slot, slotParams);
            }
        }

        int count = selected.size();
        selectionHint.setText(count < 2
                ? "Selecione no mínimo 2 emojis para criar."
                : count == 4 ? "4 emojis selecionados — mistura completa!"
                : count + " emojis selecionados — você pode escolher até 4.");
        updateOutputControls();
        fusionView.invalidate();
        if (emojiAdapter != null) {
            emojiAdapter.notifyDataSetChanged();
        }
    }

    private void refreshCategories() {
        if (categoryRow == null) {
            return;
        }
        categoryRow.removeAllViews();
        for (String group : GROUPS) {
            String label = group.equals(ALL_GROUPS) ? ALL_GROUPS : shortGroupName(group);
            TextView chip = text(label, 12, group.equals(activeGroup) ? BACKGROUND : TEXT_MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(13), 0, dp(13), 0);
            chip.setBackground(rounded(
                    group.equals(activeGroup) ? ACCENT : SURFACE, dp(18)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            params.rightMargin = dp(8);
            chip.setOnClickListener(view -> {
                activeGroup = group;
                visibleLimit = PAGE_SIZE;
                refreshCategories();
                refreshEmojiGrid();
            });
            categoryRow.addView(chip, params);
        }
    }

    private String shortGroupName(String group) {
        switch (group) {
            case "Smileys & Emotion":
                return "Rostos";
            case "People & Body":
                return "Pessoas";
            case "Animals & Nature":
                return "Animais";
            case "Food & Drink":
                return "Comida";
            case "Travel & Places":
                return "Lugares";
            case "Activities":
                return "Atividades";
            case "Objects":
                return "Objetos";
            case "Symbols":
                return "Símbolos";
            case "Flags":
                return "Bandeiras";
            default:
                return group;
        }
    }

    private void refreshEmojiGrid() {
        if (emojiGrid == null) {
            return;
        }
        String query = searchField == null ? "" : searchField.getText().toString()
                .trim().toLowerCase(Locale.ROOT);
        visible.clear();
        int matches = 0;
        for (EmojiItem item : catalog) {
            if (!activeGroup.equals(ALL_GROUPS) && !item.group.equals(activeGroup)) {
                continue;
            }
            if (!query.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            if (matches++ < visibleLimit) {
                visible.add(item);
            }
        }
        emojiAdapter.notifyDataSetChanged();

        int columns = Math.max(4, getResources().getDisplayMetrics().widthPixels / dp(54));
        emojiGrid.setNumColumns(columns);
        int rows = (visible.size() + columns - 1) / columns;
        if (emojiGrid.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) emojiGrid.getLayoutParams();
            params.height = dp(Math.max(54, rows * 54));
            emojiGrid.setLayoutParams(params);
        }
        loadMoreButton.setVisibility(matches > visibleLimit ? View.VISIBLE : View.GONE);
        loadMoreButton.setText("Carregar mais emojis  ·  " + visibleLimit + " de " + matches);
    }

    private void toggleEmoji(EmojiItem item) {
        int existing = selected.indexOf(item);
        if (existing >= 0) {
            selected.remove(existing);
        } else if (selected.size() < 4) {
            selected.add(item);
        } else {
            Toast.makeText(this, "A fusão aceita no máximo 4 emojis.", Toast.LENGTH_SHORT).show();
            return;
        }

        generatedFusion = null;
        refreshSelection();
    }

    private void updateOutputControls() {
        boolean canCreateFusion = selected.size() >= 2 && selected.size() <= 4;
        boolean hasFusion = generatedFusion != null && generatedFusion.equals(selected);
        if (!hasFusion) {
            generatedFusion = null;
        }

        createFusionButton.setEnabled(canCreateFusion);
        createFusionButton.setAlpha(canCreateFusion ? 1f : 0.45f);
        saveFusionButton.setEnabled(hasFusion);
        exportPngButton.setEnabled(hasFusion);
        saveFusionButton.setAlpha(hasFusion ? 1f : 0.45f);
        exportPngButton.setAlpha(hasFusion ? 1f : 0.45f);
        if (!hasFusion) {
            resultTitle.setText(canCreateFusion
                    ? "Toque em Fazer fusão para gerar o resultado."
                    : "Sua criação aparecerá aqui");
            fusionView.invalidate();
            return;
        }

        int knownPairs = mappedPairCount(generatedFusion);
        resultTitle.setText(knownPairs > 0
                ? knownPairs + " par(es) do mapa aberto · fusão composta offline."
                : "Fusão composta localmente em camadas.");
        fusionView.invalidate();
    }

    private void createFusion() {
        if (selected.size() < 2 || selected.size() > 4) {
            Toast.makeText(this, "Escolha de 2 a 4 emojis antes de fazer a fusão.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        generatedFusion = new ArrayList<>(selected);
        updateOutputControls();
        Toast.makeText(this, "Fusão criada offline.", Toast.LENGTH_SHORT).show();
    }

    private void clearSelection() {
        selected.clear();
        generatedFusion = null;
        refreshSelection();
    }

    private JSONArray readSavedFusions() throws JSONException {
        String saved = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                .getString(SAVED_FUSIONS_KEY, "[]");
        return new JSONArray(saved);
    }

    private void saveFusion() {
        if (generatedFusion == null) {
            return;
        }

        try {
            JSONArray saved = readSavedFusions();
            JSONArray fusion = new JSONArray();
            for (EmojiItem item : generatedFusion) {
                fusion.put(item.emoji);
            }
            if (containsFusion(saved, fusion)) {
                Toast.makeText(this, "Essa fusão já está na coleção.", Toast.LENGTH_SHORT).show();
                return;
            }
            saved.put(fusion);
            boolean stored = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                    .edit().putString(SAVED_FUSIONS_KEY, saved.toString()).commit();
            if (!stored) {
                Toast.makeText(this, "Não foi possível salvar a fusão.", Toast.LENGTH_LONG).show();
                return;
            }
            refreshCollectionButton();
            Toast.makeText(this, "Fusão salva na coleção local.", Toast.LENGTH_SHORT).show();
        } catch (JSONException error) {
            Toast.makeText(this, "A coleção local não pôde ser lida.", Toast.LENGTH_LONG).show();
        }
    }

    private boolean containsFusion(JSONArray saved, JSONArray candidate) throws JSONException {
        for (int i = 0; i < saved.length(); i++) {
            JSONArray existing = saved.getJSONArray(i);
            if (existing.length() != candidate.length()) {
                continue;
            }
            boolean same = true;
            for (int j = 0; j < existing.length(); j++) {
                if (!existing.getString(j).equals(candidate.getString(j))) {
                    same = false;
                    break;
                }
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    private void refreshCollectionButton() {
        try {
            collectionButton.setText("Minha coleção · " + readSavedFusions().length());
        } catch (JSONException error) {
            throw new IllegalStateException("A coleção local está corrompida.", error);
        }
    }

    private void showCollection() {
        final JSONArray saved;
        try {
            saved = readSavedFusions();
        } catch (JSONException error) {
            Toast.makeText(this, "A coleção local não pôde ser lida.", Toast.LENGTH_LONG).show();
            return;
        }

        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle("Minha coleção")
                .setNegativeButton("Fechar", null)
                .setNeutralButton("Esvaziar", (window, which) -> confirmClearCollection());
        if (saved.length() == 0) {
            dialog.setMessage("As fusões salvas aparecerão aqui.");
        } else {
            CharSequence[] labels = new CharSequence[saved.length()];
            try {
                for (int i = 0; i < saved.length(); i++) {
                    JSONArray fusion = saved.getJSONArray(i);
                    StringBuilder label = new StringBuilder();
                    for (int j = 0; j < fusion.length(); j++) {
                        label.append(fusion.getString(j));
                    }
                    labels[i] = label.toString();
                }
            } catch (JSONException error) {
                Toast.makeText(this, "A coleção local não pôde ser lida.", Toast.LENGTH_LONG).show();
                return;
            }
            dialog.setItems(labels, (window, index) -> restoreFusion(saved, index));
        }
        dialog.show();
    }

    private void restoreFusion(JSONArray saved, int index) {
        try {
            JSONArray fusion = saved.getJSONArray(index);
            selected.clear();
            for (int i = 0; i < fusion.length(); i++) {
                String emoji = fusion.getString(i);
                EmojiItem item = findEmoji(emoji);
                if (item == null) {
                    Toast.makeText(this, "Um emoji salvo não está mais no catálogo.", Toast.LENGTH_LONG).show();
                    return;
                }
                selected.add(item);
            }
            generatedFusion = new ArrayList<>(selected);
            refreshSelection();
        } catch (JSONException error) {
            Toast.makeText(this, "A fusão salva não pôde ser aberta.", Toast.LENGTH_LONG).show();
        }
    }

    private EmojiItem findEmoji(String emoji) {
        for (EmojiItem item : catalog) {
            if (item.emoji.equals(emoji)) {
                return item;
            }
        }
        return null;
    }

    private void confirmClearCollection() {
        new AlertDialog.Builder(this)
                .setTitle("Esvaziar coleção?")
                .setMessage("As fusões salvas serão removidas deste aparelho.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Esvaziar", (dialog, which) -> {
                    boolean cleared = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                            .edit().remove(SAVED_FUSIONS_KEY).commit();
                    if (cleared) {
                        refreshCollectionButton();
                        Toast.makeText(this, "Coleção apagada.", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Não foi possível apagar a coleção.", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void exportFusionPng() {
        if (generatedFusion == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            savePngToGallery();
        } else {
            createPngDocument();
        }
    }

    private Bitmap createFusionBitmap() {
        int sourceWidth = fusionView.getWidth();
        int sourceHeight = fusionView.getHeight();
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalStateException("A prévia da fusão ainda não está pronta.");
        }
        int outputWidth = 1024;
        int outputHeight = Math.round(outputWidth * sourceHeight / (float) sourceWidth);
        Bitmap bitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(outputWidth / (float) sourceWidth, outputHeight / (float) sourceHeight);
        fusionView.draw(canvas);
        return bitmap;
    }

    private void savePngToGallery() {
        Bitmap bitmap = createFusionBitmap();
        Uri imageUri = null;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "emoji-fusion-" + System.currentTimeMillis() + ".png");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/Emoji Fusion Mix");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            imageUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (imageUri == null) {
                throw new IOException("O sistema não criou o arquivo PNG.");
            }
            try (OutputStream output = getContentResolver().openOutputStream(imageUri)) {
                if (output == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new IOException("Não foi possível gravar o PNG.");
                }
            }
            ContentValues published = new ContentValues();
            published.put(MediaStore.Images.Media.IS_PENDING, 0);
            if (getContentResolver().update(imageUri, published, null, null) == 0) {
                throw new IOException("A imagem não pôde ser publicada na galeria.");
            }
            Toast.makeText(this, "PNG salvo na galeria.", Toast.LENGTH_SHORT).show();
        } catch (IOException | SecurityException error) {
            if (imageUri != null) {
                getContentResolver().delete(imageUri, null, null);
            }
            Toast.makeText(this, "Falha ao exportar o PNG.", Toast.LENGTH_LONG).show();
        } finally {
            bitmap.recycle();
        }
    }

    private void createPngDocument() {
        pendingExportBitmap = createFusionBitmap();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/png");
        intent.putExtra(Intent.EXTRA_TITLE, "emoji-fusion-" + System.currentTimeMillis() + ".png");
        try {
            startActivityForResult(intent, EXPORT_REQUEST_CODE);
        } catch (android.content.ActivityNotFoundException error) {
            pendingExportBitmap.recycle();
            pendingExportBitmap = null;
            Toast.makeText(this, "Nenhum seletor de arquivos está disponível.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != EXPORT_REQUEST_CODE) {
            return;
        }
        Bitmap bitmap = pendingExportBitmap;
        pendingExportBitmap = null;
        if (bitmap == null) {
            return;
        }
        try {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                try (OutputStream output = getContentResolver().openOutputStream(data.getData())) {
                    if (output == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw new IOException("Não foi possível gravar o PNG.");
                    }
                }
                Toast.makeText(this, "PNG exportado.", Toast.LENGTH_SHORT).show();
            }
        } catch (IOException | SecurityException error) {
            Toast.makeText(this, "Falha ao exportar o PNG.", Toast.LENGTH_LONG).show();
        } finally {
            bitmap.recycle();
        }
    }

    private TextView actionButton(String label, int background, int foreground) {
        TextView button = text(label, 14, foreground, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(background, dp(16)));
        return button;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class EmojiAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visible.size();
        }

        @Override
        public EmojiItem getItem(int position) {
            return visible.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, android.view.ViewGroup parent) {
            TextView cell = convertView instanceof TextView ? (TextView) convertView : new TextView(MainActivity.this);
            EmojiItem item = getItem(position);
            cell.setText(item.emoji);
            cell.setTextSize(27);
            cell.setTypeface(emojiTypeface);
            cell.setGravity(Gravity.CENTER);
            cell.setContentDescription(item.name);
            cell.setBackground(rounded(selected.contains(item)
                    ? Color.rgb(83, 61, 118) : Color.rgb(27, 21, 42), dp(13)));
            cell.setOnClickListener(view -> toggleEmoji(item));
            return cell;
        }
    }

    private final class FusionView extends View {
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint emojiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mapLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private final int[][] palettes = {
                {Color.rgb(255, 154, 158), Color.rgb(123, 92, 250)},
                {Color.rgb(255, 191, 105), Color.rgb(234, 84, 121)},
                {Color.rgb(95, 220, 191), Color.rgb(89, 107, 235)},
                {Color.rgb(247, 211, 96), Color.rgb(244, 117, 80)},
                {Color.rgb(189, 147, 249), Color.rgb(81, 80, 182)}
        };

        FusionView(Context context) {
            super(context);
            bubblePaint.setColor(0x66FFFFFF);
            outlinePaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStrokeWidth(dp(2));
            outlinePaint.setColor(0xBFFFFFFF);
            emojiPaint.setTextAlign(Paint.Align.CENTER);
            emojiPaint.setTypeface(emojiTypeface);
            sparklePaint.setColor(0x99FFFFFF);
            mapLabelPaint.setColor(0xEEFFFFFF);
            mapLabelPaint.setTypeface(Typeface.DEFAULT_BOLD);
            mapLabelPaint.setTextSize(dp(10));
            mapLabelPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            List<EmojiItem> items = generatedFusion == null
                    ? Collections.emptyList() : generatedFusion;
            boolean hasMappedPair = mappedPairCount(items) > 0;
            int hash = 0;
            for (EmojiItem item : items) {
                hash = 31 * hash + item.emoji.hashCode();
            }
            int[] colors = palettes[(hash & 0x7fffffff) % palettes.length];
            backgroundPaint.setShader(new LinearGradient(
                    0, 0, width, height, colors[0], colors[1], Shader.TileMode.CLAMP));
            bounds.set(0, 0, width, height);
            canvas.drawRoundRect(bounds, dp(17), dp(17), backgroundPaint);
            backgroundPaint.setShader(null);

            canvas.drawCircle(width * 0.16f, height * 0.2f, dp(4), sparklePaint);
            canvas.drawCircle(width * 0.83f, height * 0.77f, dp(6), sparklePaint);
            canvas.drawCircle(width * 0.78f, height * 0.18f, dp(3), sparklePaint);
            if (hasMappedPair) {
                canvas.drawText("PAR DO MAPA ABERTO", width / 2f, dp(18), mapLabelPaint);
            }

            if (items.isEmpty()) {
                Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                hintPaint.setColor(0xDDFFFFFF);
                hintPaint.setTextAlign(Paint.Align.CENTER);
                hintPaint.setTextSize(dp(14));
                canvas.drawText("Escolha seus ingredientes", width / 2f, height / 2f, hintPaint);
                return;
            }

            float[][] positions;
            if (items.size() == 2) {
                positions = hasMappedPair
                        ? new float[][]{{0.41f, 0.51f}, {0.59f, 0.51f}}
                        : new float[][]{{0.44f, 0.52f}, {0.56f, 0.48f}};
            } else if (items.size() == 3) {
                positions = new float[][]{{0.42f, 0.43f}, {0.58f, 0.43f}, {0.5f, 0.58f}};
            } else {
                positions = new float[][]{{0.43f, 0.45f}, {0.57f, 0.45f}, {0.43f, 0.57f}, {0.57f, 0.57f}};
            }

            float radius = items.size() == 4 ? dp(33) : hasMappedPair ? dp(44) : dp(41);
            emojiPaint.setTextSize(items.size() == 4 ? dp(33) : dp(42));
            Paint.FontMetrics metrics = emojiPaint.getFontMetrics();
            float textOffset = -(metrics.ascent + metrics.descent) / 2f;
            for (int i = 0; i < items.size(); i++) {
                float x = width * positions[i][0];
                float y = height * positions[i][1];
                canvas.drawCircle(x, y, radius + dp(5), bubblePaint);
                canvas.drawCircle(x, y, radius + dp(5), outlinePaint);
                canvas.drawText(items.get(i).emoji, x, y + textOffset, emojiPaint);
            }
        }
    }

    private static final class EmojiItem {
        final String emoji;
        final String name;
        final String group;

        EmojiItem(String emoji, String name, String group) {
            this.emoji = emoji;
            this.name = name;
            this.group = group;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof EmojiItem)) {
                return false;
            }
            return emoji.equals(((EmojiItem) other).emoji);
        }

        @Override
        public int hashCode() {
            return emoji.hashCode();
        }
    }
}
