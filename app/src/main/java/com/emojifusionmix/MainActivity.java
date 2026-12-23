package com.emojifusionmix;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import android.os.Handler;
import android.os.Looper;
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
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.text.Normalizer;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(11, 15, 31);
    private static final int SURFACE = Color.rgb(26, 32, 57);
    private static final int TEXT_PRIMARY = Color.rgb(247, 249, 255);
    private static final int TEXT_MUTED = Color.rgb(168, 179, 205);
    private static final int ACCENT = Color.rgb(174, 143, 255);
    private static final int ACCENT_SECONDARY = Color.rgb(92, 211, 221);
    private static final int PAGE_SIZE = 120;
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
            "Symbols"
    };

    private final List<EmojiItem> catalog = new ArrayList<>();
    private final List<EmojiItem> selected = new ArrayList<>();
    private final List<EmojiItem> visible = new ArrayList<>();
    private JSONObject kitchenCompatibility;
    private JSONArray kitchenEmojiTable;
    private JSONArray kitchenDateTable;
    private final Map<String, String> kitchenEmojiKeys = new HashMap<>();
    private final Map<String, String> kitchenEmojiEquivalents = new HashMap<>();
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int fusionRequestId = 0;
    private boolean fusionArtworkReady = false;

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
    private ScrollView mainScrollView;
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
            loadKitchenCompatibilityData();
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
        fusionRequestId++;
        imageExecutor.shutdownNow();
        if (fusionView != null) {
            fusionView.releaseRemoteImage();
        }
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

    private void loadKitchenCompatibilityData() throws IOException, JSONException {
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("emoji-kitchen-compatibility.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
        }

        kitchenCompatibility = new JSONObject(json.toString());
        kitchenEmojiTable = kitchenCompatibility.getJSONArray("$e");
        kitchenDateTable = kitchenCompatibility.getJSONArray("$d");
        Iterator<String> keys = kitchenCompatibility.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.startsWith("$")) kitchenEmojiKeys.put(normalizeHexSequence(key), key);
        }

        StringBuilder equivalentsJson = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("emoji-kitchen-equivalences.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) equivalentsJson.append(line);
        }
        JSONObject equivalents = new JSONObject(equivalentsJson.toString());
        Iterator<String> equivalentKeys = equivalents.keys();
        while (equivalentKeys.hasNext()) {
            String alias = equivalentKeys.next();
            kitchenEmojiEquivalents.put(
                    normalizeHexSequence(alias),
                    normalizeHexSequence(equivalents.getString(alias)));
        }
    }

    private String normalizeHexSequence(String sequence) {
        StringBuilder normalized = new StringBuilder();
        for (String token : sequence.split("-")) {
            String hex = token.startsWith("u") || token.startsWith("U")
                    ? token.substring(1) : token;
            int codePoint = Integer.parseInt(hex, 16);
            if (codePoint == 0xfe0e || codePoint == 0xfe0f) continue;
            if (normalized.length() > 0) normalized.append('-');
            normalized.append(Integer.toHexString(codePoint));
        }
        return normalized.toString();
    }

    private String emojiCodepointSequence(String emoji) {
        StringBuilder sequence = new StringBuilder();
        emoji.codePoints().filter(cp -> cp != 0xfe0e && cp != 0xfe0f).forEach(cp -> {
            if (sequence.length() > 0) sequence.append('-');
            sequence.append(Integer.toHexString(cp));
        });
        return sequence.toString();
    }

    private String codepointValueAt(int index) throws JSONException {
        Object value = kitchenEmojiTable.get(index);
        if (value instanceof Number) {
            return Long.toHexString(((Number) value).longValue());
        }
        return String.valueOf(value).toLowerCase(Locale.ROOT);
    }

    private String canonicalKitchenSequence(String sequence) {
        String canonical = kitchenEmojiEquivalents.get(sequence);
        return canonical == null ? sequence : canonical;
    }

    private EmojiKitchenCombo findKitchenCombo(String firstEmoji, String secondEmoji) {
        if (kitchenCompatibility == null) return null;
        String first = canonicalKitchenSequence(emojiCodepointSequence(firstEmoji));
        String second = canonicalKitchenSequence(emojiCodepointSequence(secondEmoji));
        String firstAnchor = kitchenEmojiKeys.get(first);
        String secondAnchor = kitchenEmojiKeys.get(second);
        if (firstAnchor == null || secondAnchor == null) return null;

        EmojiKitchenCombo direct = findAnchoredCombo(firstAnchor, second);
        EmojiKitchenCombo reverse = findAnchoredCombo(secondAnchor, first);
        if (direct == null) return reverse;
        if (reverse == null) return direct;
        return direct.date.compareTo(reverse.date) >= 0 ? direct : reverse;
    }

    private EmojiKitchenCombo findAnchoredCombo(String anchor, String target) {
        JSONArray records = kitchenCompatibility.optJSONArray(anchor);
        if (records == null) return null;
        EmojiKitchenCombo newest = null;
        try {
            for (int i = 0; i < records.length(); i++) {
                JSONArray record = records.getJSONArray(i);
                int encodedIndex = record.getInt(0);
                int emojiIndex = encodedIndex < 0 ? ~encodedIndex : encodedIndex;
                if (emojiIndex < 0 || emojiIndex >= kitchenEmojiTable.length()) continue;
                String other = codepointValueAt(emojiIndex);
                if (!normalizeHexSequence(other).equals(target)) continue;

                String date = kitchenDateTable.get(record.getInt(1)).toString();
                String left = encodedIndex < 0 ? other : anchor;
                String right = encodedIndex < 0 ? anchor : other;
                EmojiKitchenCombo candidate = new EmojiKitchenCombo(left, right, date);
                if (newest == null || candidate.date.compareTo(newest.date) > 0) {
                    newest = candidate;
                }
            }
        } catch (JSONException ignored) {
            return null;
        }
        return newest;
    }

    private String googleEmojiPathPart(String codepoints) {
        StringBuilder path = new StringBuilder();
        for (String token : codepoints.toLowerCase(Locale.ROOT).split("-")) {
            String hex = token.startsWith("u") ? token.substring(1) : token;
            int codePoint;
            try {
                codePoint = Integer.parseInt(hex, 16);
            } catch (NumberFormatException ignored) {
                continue;
            }
            // O Emoji Kitchen normaliza FE0E/FE0F fora do caminho do recurso.
            if (codePoint == 0xfe0e || codePoint == 0xfe0f) continue;
            if (path.length() > 0) path.append('-');
            path.append('u').append(Integer.toHexString(codePoint));
        }
        return path.toString();
    }

    private String kitchenImageUrl(EmojiKitchenCombo combo) {
        String left = googleEmojiPathPart(combo.leftEmoji);
        String right = googleEmojiPathPart(combo.rightEmoji);
        return "https://www.gstatic.com/android/keyboard/emojikitchen/"
                + combo.date + "/" + left + "/" + left + "_" + right + ".png";
    }

    private void loadKitchenImageForFusion() {
        if (generatedFusion == null || generatedFusion.size() != 2) return;
        EmojiKitchenCombo combo = findKitchenCombo(
                generatedFusion.get(0).emoji, generatedFusion.get(1).emoji);
        if (combo == null) {
            fusionArtworkReady = false;
            fusionView.showUnavailable();
            updateOutputControls();
            resultTitle.setText(
                    "Esta dupla ainda não possui adesivo oficial no Emoji Kitchen. Escolha outra combinação.");
            return;
        }

        final int requestId = ++fusionRequestId;
        final String imageUrl = kitchenImageUrl(combo);
        fusionView.showLoading();
        resultTitle.setText("Buscando o adesivo desta dupla no Emoji Kitchen…");
        imageExecutor.execute(() -> {
            Bitmap downloaded = null;
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(imageUrl).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);
                connection.setRequestMethod("GET");
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", "EmojiFusionMix/1.4 Android");
                connection.setRequestProperty("Accept", "image/png,image/*");
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                    throw new IOException("Não foi possível carregar a imagem.");
                }
                try (InputStream stream = connection.getInputStream()) {
                    downloaded = BitmapFactory.decodeStream(stream);
                }
                if (downloaded == null) throw new IOException("Imagem inválida.");
            } catch (Exception ignored) {
                downloaded = null;
            } finally {
                if (connection != null) connection.disconnect();
            }

            final Bitmap result = downloaded;
            mainHandler.post(() -> {
                if (requestId != fusionRequestId || isFinishing() || isDestroyed()) {
                    if (result != null && !result.isRecycled()) result.recycle();
                    return;
                }
                if (result != null) {
                    fusionArtworkReady = true;
                    fusionView.setRemoteImage(result);
                    updateOutputControls();
                    resultTitle.setText("✨ Adesivo oficial do Emoji Kitchen carregado.");
                } else {
                    fusionArtworkReady = false;
                    fusionView.showDownloadError();
                    updateOutputControls();
                    resultTitle.setText(
                            "Esta dupla é compatível, mas o adesivo não foi baixado. Verifique a internet e toque em Fazer fusão para tentar novamente.");
                }
            });
        });
    }

    private View createScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);

        mainScrollView = new ScrollView(this);
        ScrollView scrollView = mainScrollView;
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(BACKGROUND);
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(24), dp(18), dp(16));
        scrollView.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView eyebrow = text("✦  EMOJI KITCHEN  •  EMOJI FUSION MIX", 11,
                ACCENT_SECONDARY, true);
        eyebrow.setLetterSpacing(0.07f);
        content.addView(eyebrow);

        TextView title = text("Crie sua fusão", 30, TEXT_PRIMARY, true);
        title.setPadding(0, dp(7), 0, 0);
        content.addView(title);

        TextView subtitle = text(
                "Escolha exatamente dois emojis e descubra a arte disponível para essa dupla.",
                14, TEXT_MUTED, false);
        subtitle.setPadding(0, dp(5), 0, dp(22));
        content.addView(subtitle);

        content.addView(sectionTitle("Sua dupla", "2 EMOJIS"));
        selectedSlots = new LinearLayout(this);
        selectedSlots.setOrientation(LinearLayout.HORIZONTAL);
        selectedSlots.setGravity(Gravity.CENTER);
        selectedSlots.setPadding(0, dp(14), 0, dp(8));
        content.addView(selectedSlots);

        selectionHint = text("Selecione dois emojis no catálogo abaixo.", 12,
                TEXT_MUTED, false);
        selectionHint.setGravity(Gravity.CENTER);
        selectionHint.setPadding(0, dp(3), 0, dp(18));
        content.addView(selectionHint);

        content.addView(sectionTitle("Resultado da fusão", "EMOJI KITCHEN"));
        FrameLayout previewCard = new FrameLayout(this);
        previewCard.setBackground(rounded(SURFACE, dp(24)));
        previewCard.setPadding(dp(7), dp(7), dp(7), dp(7));
        fusionView = new FusionView(this);
        previewCard.addView(fusionView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(230)));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.bottomMargin = dp(8);
        content.addView(previewCard, previewParams);

        resultTitle = text("Sua criação aparecerá aqui", 13, TEXT_MUTED, true);
        resultTitle.setGravity(Gravity.CENTER);
        resultTitle.setPadding(dp(6), dp(9), dp(6), dp(15));
        content.addView(resultTitle);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        saveFusionButton = actionButton("💾  Salvar fusão", ACCENT, BACKGROUND);
        saveFusionButton.setOnClickListener(view -> saveFusion());
        actions.addView(saveFusionButton, new LinearLayout.LayoutParams(0, dp(50), 1f));
        exportPngButton = actionButton("📤  Exportar PNG", SURFACE, TEXT_PRIMARY);
        LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(0, dp(50), 1f);
        exportParams.leftMargin = dp(10);
        actions.addView(exportPngButton, exportParams);
        exportPngButton.setOnClickListener(view -> exportFusionPng());
        content.addView(actions);

        LinearLayout secondaryActions = new LinearLayout(this);
        secondaryActions.setGravity(Gravity.CENTER_VERTICAL);
        secondaryActions.setPadding(0, dp(7), 0, dp(13));
        collectionButton = text("📚  Minha coleção · 0", 12, ACCENT_SECONDARY, true);
        collectionButton.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        collectionButton.setOnClickListener(view -> showCollection());
        secondaryActions.addView(collectionButton, new LinearLayout.LayoutParams(0, dp(40), 1f));
        TextView resetButton = actionButton("↻  Resetar tudo", SURFACE, TEXT_PRIMARY);
        resetButton.setTextSize(14);
        resetButton.setContentDescription("Resetar seleção, busca e categoria");
        resetButton.setOnClickListener(view -> clearSelection());
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        resetParams.leftMargin = dp(8);
        secondaryActions.addView(resetButton, resetParams);
        content.addView(secondaryActions);

        content.addView(sectionTitle("Escolha seus emojis",
                formatCount(catalog.size()) + " EMOJIS COMPATÍVEIS COM O EMOJI KITCHEN"));
        searchField = new EditText(this);
        searchField.setSingleLine(true);
        searchField.setTextSize(14);
        searchField.setTextColor(TEXT_PRIMARY);
        searchField.setHintTextColor(TEXT_MUTED);
        searchField.setHint("🔍 Buscar emoji (ex.: coração, gato, ❤️...)");
        searchField.setPadding(dp(15), 0, dp(15), 0);
        searchField.setBackground(rounded(SURFACE, dp(16)));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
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

        loadMoreButton = text("Carregar mais emojis", 13, ACCENT_SECONDARY, true);
        loadMoreButton.setGravity(Gravity.CENTER);
        loadMoreButton.setPadding(0, dp(14), 0, dp(20));
        loadMoreButton.setOnClickListener(view -> {
            visibleLimit += PAGE_SIZE;
            refreshEmojiGrid();
        });
        content.addView(loadMoreButton);

        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                visibleLimit = PAGE_SIZE;
                refreshEmojiGrid();
            }
            @Override public void afterTextChanged(Editable value) {}
        });

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(18), dp(9), dp(18), dp(13));
        bottomBar.setBackground(rounded(Color.rgb(20, 26, 48), dp(20)));
        TextView bottomHint = text("Escolha dois emojis para ativar a fusão", 11,
                TEXT_MUTED, false);
        bottomHint.setGravity(Gravity.CENTER);
        bottomHint.setPadding(0, 0, 0, dp(8));
        bottomBar.addView(bottomHint);

        createFusionButton = actionButton("✨  Fazer fusão", ACCENT, BACKGROUND);
        createFusionButton.setTextSize(16);
        createFusionButton.setBackground(gradient(ACCENT, ACCENT_SECONDARY, dp(18)));
        createFusionButton.setElevation(dp(3));
        createFusionButton.setOnClickListener(view -> createFusion());
        bottomBar.addView(createFusionButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));
        root.addView(bottomBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return root;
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
        if (selectedSlots == null) return;
        selectedSlots.removeAllViews();
        for (int i = 0; i < 2; i++) {
            if (i > 0) {
                TextView plus = text("+", 25, ACCENT_SECONDARY, true);
                plus.setGravity(Gravity.CENTER);
                selectedSlots.addView(plus, new LinearLayout.LayoutParams(dp(42), dp(72)));
            }
            LinearLayout.LayoutParams slotParams = new LinearLayout.LayoutParams(dp(78), dp(78));
            if (i < selected.size()) {
                EmojiItem item = selected.get(i);
                TextView slot = text(item.emoji, 33, TEXT_PRIMARY, false);
                slot.setTypeface(emojiTypeface);
                slot.setGravity(Gravity.CENTER);
                slot.setContentDescription("Remover " + item.name + " da seleção");
                slot.setBackground(rounded(Color.rgb(48, 52, 86), dp(22)));
                slot.setElevation(dp(2));
                slot.setOnClickListener(view -> toggleEmoji(item));
                selectedSlots.addView(slot, slotParams);
            } else {
                TextView slot = text("＋", 27, TEXT_MUTED, false);
                slot.setGravity(Gravity.CENTER);
                slot.setBackground(rounded(SURFACE, dp(22)));
                selectedSlots.addView(slot, slotParams);
            }
        }
        int count = selected.size();
        selectionHint.setText(count == 0
                ? "Selecione dois emojis no catálogo abaixo."
                : count == 1
                ? "Falta escolher mais um emoji para completar a dupla."
                : "Dupla pronta! Toque em Fazer fusão.");
        updateOutputControls();
        fusionView.invalidate();
        if (emojiAdapter != null) emojiAdapter.notifyDataSetChanged();
    }

    private void refreshCategories() {
        if (categoryRow == null) {
            return;
        }
        categoryRow.removeAllViews();
        for (String group : GROUPS) {
            String label = group.equals(ALL_GROUPS)
                    ? "Todos (" + formatCount(catalog.size()) + ")" : shortGroupName(group);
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

    private String formatCount(int count) {
        return String.format(Locale.ROOT, "%,d", count).replace(",", ".");
    }

    private String shortGroupName(String group) {
        switch (group) {
            case "Smileys & Emotion": return "😊 Rostos";
            case "People & Body": return "🧑 Pessoas";
            case "Animals & Nature": return "🐾 Animais";
            case "Food & Drink": return "🍎 Comida";
            case "Travel & Places": return "🌍 Lugares";
            case "Activities": return "⚽ Atividades";
            case "Objects": return "💡 Objetos";
            case "Symbols": return "🔣 Símbolos";
            default: return group;
        }
    }

    private boolean matchesSearch(EmojiItem item, String query) {
        if (item.emoji.contains(query)) return true;
        String normalizedQuery = normalizeSearchText(query);
        String searchable = item.name + " " + item.group + " " + portugueseAliases(item);
        return normalizeSearchText(searchable).contains(normalizedQuery);
    }

    private String normalizeSearchText(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private String portugueseAliases(EmojiItem item) {
        String name = item.name.toLowerCase(Locale.ROOT);
        StringBuilder aliases = new StringBuilder();

        if (name.contains("heart")) aliases.append(" coração coracao amor ");
        if (name.contains("face") || name.contains("head")) aliases.append(" rosto cara cabeca ");
        if (name.contains("smile") || name.contains("grin")) aliases.append(" sorriso sorrir feliz alegria ");
        if (name.contains("cry") || name.contains("tear")) aliases.append(" choro chorando lagrima triste ");
        if (name.contains("cat")) aliases.append(" gato gata felino ");
        if (name.contains("dog")) aliases.append(" cachorro cao cadela ");
        if (name.contains("bird")) aliases.append(" passaro ave ");
        if (name.contains("fish")) aliases.append(" peixe ");
        if (name.contains("snake")) aliases.append(" cobra serpente ");
        if (name.contains("turtle")) aliases.append(" tartaruga ");
        if (name.contains("bear")) aliases.append(" urso ");
        if (name.contains("flower")) aliases.append(" flor flores ");
        if (name.contains("tree")) aliases.append(" arvore planta ");
        if (name.contains("sun")) aliases.append(" sol ensolarado ");
        if (name.contains("moon")) aliases.append(" lua noite ");
        if (name.contains("star")) aliases.append(" estrela estrelas ");
        if (name.contains("rainbow")) aliases.append(" arco iris ");
        if (name.contains("unicorn")) aliases.append(" unicornio ");
        if (name.contains("fire")) aliases.append(" fogo chama incendio ");
        if (name.contains("coffee")) aliases.append(" cafe bebida ");
        if (name.contains("tea")) aliases.append(" cha bebida ");
        if (name.contains("pizza")) aliases.append(" pizza comida ");
        if (name.contains("cake")) aliases.append(" bolo doce sobremesa ");
        if (name.contains("bread")) aliases.append(" pao comida ");
        if (name.contains("banana")) aliases.append(" banana fruta ");
        if (name.contains("apple")) aliases.append(" maca fruta ");
        if (name.contains("money") || name.contains("dollar")) aliases.append(" dinheiro moeda ");
        if (name.contains("skull")) aliases.append(" caveira cranio ");
        if (name.contains("ghost")) aliases.append(" fantasma assombracao ");
        if (name.contains("robot")) aliases.append(" robo maquina ");
        if (name.contains("alien")) aliases.append(" alienigena extraterrestre ");
        if (name.contains("rocket")) aliases.append(" foguete espaco ");
        if (name.contains("airplane") || name.contains("plane")) aliases.append(" aviao aeronave ");
        if (name.contains("car") || name.contains("automobile") || name.contains("vehicle"))
            aliases.append(" carro automovel veículo veiculo automóvel veículo utilitário suv ");
        if (name.contains("truck") || name.contains("lorry"))
            aliases.append(" caminhão caminhao carreta caminhonete ");
        if (name.contains("bus")) aliases.append(" onibus ônibus transporte coletivo ");
        if (name.contains("train") || name.contains("railway") || name.contains("rail"))
            aliases.append(" trem trem-bala trem bala ferrovia trilho monotrilho bonde metrô metro ");
        if (name.contains("ship") || name.contains("boat") || name.contains("sailboat")
                || name.contains("ferry"))
            aliases.append(" navio barco embarcação embarcacao balsa veleiro lancha ");
        if (name.contains("taxi")) aliases.append(" taxi táxi ");
        if (name.contains("traffic light")) aliases.append(" semaforo semáforo sinal de transito sinal de trânsito ");
        if (name.contains("stop sign") || name.contains("construction") || name.contains("sign"))
            aliases.append(" placa placas sinal sinais transito trânsito aviso ");
        if (name.contains("trophy")) aliases.append(" trofeu troféu premio prêmio conquista ");
        if (name.contains("medal")) aliases.append(" medalha medalhas premio prêmio pódio podio ");
        if (name.contains("light bulb") || name.contains("flashlight"))
            aliases.append(" lampada lâmpada lanterna luz iluminacao iluminação ");
        if (name.contains("mushroom")) aliases.append(" cogumelo cogumelos fungo fungos ");
        if (name.contains("desert")) aliases.append(" deserto areia ");
        if (name.contains("tree")) aliases.append(" arvore árvore arvoredo natureza ");
        if (name.contains("flower")) aliases.append(" flor flores natureza ");
        if (name.contains("bicycle") || name.contains("bike")) aliases.append(" bicicleta bike ");
        if (name.contains("phone")) aliases.append(" celular telefone ");
        if (name.contains("computer")) aliases.append(" computador pc ");
        if (name.contains("book")) aliases.append(" livro leitura ");
        if (name.contains("key")) aliases.append(" chave ");
        if (name.contains("lock")) aliases.append(" cadeado fechadura ");
        if (name.contains("pizza")) aliases.append(" pizza ");
        if (name.contains("eggplant")) aliases.append(" berinjela ");
        if (name.contains("rain")) aliases.append(" chuva ");
        if (name.contains("snow")) aliases.append(" neve gelo ");
        if (name.contains("flag")) aliases.append(" bandeira pais ");
        if (name.contains("hand")) aliases.append(" mao maos ");
        if (name.contains("foot")) aliases.append(" pe pes ");
        if (name.contains("muscle")) aliases.append(" musculo forte ");
        if (name.contains("king") || name.contains("crown")) aliases.append(" rei rainha coroa ");
        if (name.contains("ring")) aliases.append(" anel aliança ");
        if (name.contains("gift")) aliases.append(" presente pacote ");
        if (name.contains("clock") || name.contains("watch")) aliases.append(" relogio hora ");

        switch (item.group) {
            case "Smileys & Emotion": aliases.append(" emocoes rostos carinhas "); break;
            case "People & Body": aliases.append(" pessoas corpo maos "); break;
            case "Animals & Nature": aliases.append(" animais natureza plantas "); break;
            case "Food & Drink": aliases.append(" comida bebida alimentos "); break;
            case "Travel & Places": aliases.append(" viagem lugares transporte "); break;
            case "Activities": aliases.append(" atividades esporte jogos "); break;
            case "Objects": aliases.append(" objetos coisas "); break;
            case "Symbols": aliases.append(" simbolos sinais "); break;
            default: break;
        }
        return aliases.toString();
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
            if (!query.isEmpty() && !matchesSearch(item, query)) {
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
        loadMoreButton.setText("Mostrar mais emojis  ·  "
                + formatCount(Math.min(visibleLimit, matches)) + " de " + formatCount(matches));
    }

    private void toggleEmoji(EmojiItem item) {
        int existing = selected.indexOf(item);
        if (existing >= 0) {
            selected.remove(existing);
        } else if (selected.size() < 2) {
            selected.add(item);
        } else {
            Toast.makeText(this, "O Emoji Fusion Mix combina apenas dois emojis por vez.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        fusionRequestId++;
        fusionArtworkReady = false;
        generatedFusion = null;
        fusionView.clearRemoteImage();
        refreshSelection();
    }

    private void updateOutputControls() {
        boolean canCreateFusion = selected.size() == 2;
        boolean hasFusion = fusionArtworkReady && generatedFusion != null
                && generatedFusion.size() == 2 && generatedFusion.equals(selected);
        createFusionButton.setEnabled(canCreateFusion);
        createFusionButton.setAlpha(canCreateFusion ? 1f : 0.68f);
        saveFusionButton.setEnabled(hasFusion);
        exportPngButton.setEnabled(hasFusion);
        saveFusionButton.setAlpha(hasFusion ? 1f : 0.42f);
        exportPngButton.setAlpha(hasFusion ? 1f : 0.42f);
        if (!hasFusion) {
            resultTitle.setText(canCreateFusion
                    ? "Toque em Fazer fusão para buscar o adesivo da dupla."
                    : "Sua criação aparecerá aqui.");
            if (generatedFusion == null || generatedFusion.size() != 2) {
                fusionView.clearRemoteImage();
            }
        }
    }

    private void createFusion() {
        if (selected.size() != 2) {
            Toast.makeText(this, "Escolha exatamente dois emojis antes de fazer a fusão.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        fusionArtworkReady = false;
        generatedFusion = new ArrayList<>(selected);
        updateOutputControls();
        loadKitchenImageForFusion();
    }

    private void clearSelection() {
        fusionRequestId++;
        fusionArtworkReady = false;
        selected.clear();
        generatedFusion = null;
        fusionView.clearRemoteImage();
        activeGroup = ALL_GROUPS;
        visibleLimit = PAGE_SIZE;
        if (searchField != null) searchField.setText("");
        refreshCategories();
        refreshEmojiGrid();
        refreshSelection();
        if (mainScrollView != null) mainScrollView.smoothScrollTo(0, 0);
        Toast.makeText(this, "Tela resetada. Catálogo em Todos.", Toast.LENGTH_SHORT).show();
    }

    private JSONArray readSavedFusions() throws JSONException {
        String saved = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                .getString(SAVED_FUSIONS_KEY, "[]");
        return new JSONArray(saved);
    }

    private void saveFusion() {
        if (generatedFusion == null || generatedFusion.size() != 2) return;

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
            if (existing.length() != 2 || candidate.length() != 2) continue;
            String a = existing.getString(0);
            String b = existing.getString(1);
            String x = candidate.getString(0);
            String y = candidate.getString(1);
            if ((a.equals(x) && b.equals(y)) || (a.equals(y) && b.equals(x))) {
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

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView summary = text(
                saved.length() == 0
                        ? "Suas combinações salvas aparecerão aqui."
                        : saved.length() + (saved.length() == 1
                                ? " combinação salva neste aparelho"
                                : " combinações salvas neste aparelho"),
                12, TEXT_MUTED, false);
        summary.setPadding(dp(2), dp(4), dp(2), dp(12));
        list.addView(summary);

        final AlertDialog[] dialogHolder = new AlertDialog[1];
        if (saved.length() == 0) {
            TextView empty = text("✨\n\nSua coleção ainda está vazia.\nFaça uma fusão e toque em Salvar fusão.",
                    15, TEXT_MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(28), dp(12), dp(28));
            empty.setBackground(rounded(SURFACE, dp(18)));
            list.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        } else {
            for (int i = 0; i < saved.length(); i++) {
                final int index = i;
                try {
                    JSONArray fusion = saved.getJSONArray(i);
                    if (fusion.length() != 2) continue;
                    String first = fusion.getString(0);
                    String second = fusion.getString(1);
                    EmojiItem firstItem = findEmoji(first);
                    EmojiItem secondItem = findEmoji(second);
                    String firstName = firstItem == null ? "Emoji" : firstItem.name;
                    String secondName = secondItem == null ? "Emoji" : secondItem.name;

                    LinearLayout card = new LinearLayout(this);
                    card.setOrientation(LinearLayout.HORIZONTAL);
                    card.setGravity(Gravity.CENTER_VERTICAL);
                    card.setPadding(dp(10), dp(10), dp(10), dp(10));
                    card.setBackground(rounded(SURFACE, dp(17)));
                    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    cardParams.bottomMargin = dp(9);
                    list.addView(card, cardParams);

                    TextView preview = text(first + "  " + second, 25, TEXT_PRIMARY, false);
                    preview.setTypeface(emojiTypeface);
                    preview.setGravity(Gravity.CENTER);
                    card.addView(preview, new LinearLayout.LayoutParams(dp(86), dp(66)));

                    LinearLayout details = new LinearLayout(this);
                    details.setOrientation(LinearLayout.VERTICAL);
                    details.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(details, new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    TextView names = text(firstName + " + " + secondName, 12, TEXT_PRIMARY, true);
                    names.setMaxLines(2);
                    details.addView(names);
                    TextView caption = text("Combinação salva", 10, TEXT_MUTED, false);
                    caption.setPadding(0, dp(4), 0, 0);
                    details.addView(caption);

                    LinearLayout actions = new LinearLayout(this);
                    actions.setOrientation(LinearLayout.VERTICAL);
                    actions.setGravity(Gravity.CENTER);
                    card.addView(actions, new LinearLayout.LayoutParams(dp(62),
                            LinearLayout.LayoutParams.WRAP_CONTENT));
                    TextView openButton = actionButton("Abrir", ACCENT, BACKGROUND);
                    openButton.setTextSize(11);
                    actions.addView(openButton, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));
                    TextView deleteButton = actionButton("Excluir", Color.rgb(79, 43, 66), TEXT_PRIMARY);
                    deleteButton.setTextSize(10);
                    LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, dp(30));
                    deleteParams.topMargin = dp(5);
                    actions.addView(deleteButton, deleteParams);

                    openButton.setOnClickListener(view -> {
                        if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                        restoreFusion(saved, index);
                    });
                    deleteButton.setOnClickListener(view -> {
                        removeSavedFusion(saved, index);
                        if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                        showCollection();
                    });
                } catch (JSONException ignored) {
                    // Ignora somente o item inválido; os demais continuam acessíveis.
                }
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("📚 Minha coleção · " + saved.length())
                .setView(scroll)
                .setNegativeButton("Fechar", null);
        if (saved.length() > 0) {
            builder.setNeutralButton("Esvaziar", (window, which) -> confirmClearCollection());
        }
        dialogHolder[0] = builder.create();
        dialogHolder[0].show();
    }

    private void removeSavedFusion(JSONArray saved, int removeIndex) {
        try {
            JSONArray updated = new JSONArray();
            for (int i = 0; i < saved.length(); i++) {
                if (i != removeIndex) updated.put(saved.get(i));
            }
            boolean stored = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                    .edit().putString(SAVED_FUSIONS_KEY, updated.toString()).commit();
            if (!stored) {
                Toast.makeText(this, "Não foi possível excluir essa combinação.", Toast.LENGTH_LONG).show();
                return;
            }
            refreshCollectionButton();
            Toast.makeText(this, "Combinação removida da coleção.", Toast.LENGTH_SHORT).show();
        } catch (JSONException error) {
            Toast.makeText(this, "A coleção local não pôde ser atualizada.", Toast.LENGTH_LONG).show();
        }
    }

    private void restoreFusion(JSONArray saved, int index) {
        try {
            JSONArray fusion = saved.getJSONArray(index);
            if (fusion.length() != 2) {
                Toast.makeText(this,
                        "Esta fusão antiga não tem exatamente dois emojis e não pode ser aberta.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            fusionArtworkReady = false;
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
            loadKitchenImageForFusion();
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
        if (!fusionArtworkReady || generatedFusion == null) {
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

    private GradientDrawable gradient(int startColor, int endColor, int radius) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{startColor, endColor});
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
                    ? Color.rgb(75, 66, 132) : Color.rgb(25, 31, 56), dp(13)));
            cell.setOnClickListener(view -> toggleEmoji(item));
            return cell;
        }
    }

    private final class FusionView extends View {
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds = new RectF();
        private Bitmap remoteBitmap;
        private boolean loading;
        private boolean unavailable;
        private boolean downloadFailed;
        private final int[][] palettes = {
                {Color.rgb(65, 86, 160), Color.rgb(142, 82, 183)},
                {Color.rgb(36, 142, 155), Color.rgb(82, 91, 184)},
                {Color.rgb(156, 83, 143), Color.rgb(74, 93, 174)},
                {Color.rgb(77, 105, 171), Color.rgb(55, 154, 162)}
        };

        FusionView(Context context) {
            super(context);
            sparklePaint.setColor(0x99FFFFFF);
        }

        void showLoading() {
            loading = true; unavailable = false; downloadFailed = false;
            clearBitmap(); invalidate();
        }
        void setRemoteImage(Bitmap bitmap) {
            loading = false; unavailable = false; downloadFailed = false;
            clearBitmap(); remoteBitmap = bitmap; invalidate();
        }
        void showUnavailable() {
            loading = false; unavailable = true; downloadFailed = false;
            clearBitmap(); invalidate();
        }
        void showDownloadError() {
            loading = false; unavailable = false; downloadFailed = true;
            clearBitmap(); invalidate();
        }
        void clearRemoteImage() {
            loading = false; unavailable = false; downloadFailed = false;
            clearBitmap(); invalidate();
        }
        void releaseRemoteImage() {
            loading = false; unavailable = false; downloadFailed = false;
            clearBitmap();
        }

        private void clearBitmap() {
            if (remoteBitmap != null) {
                if (!remoteBitmap.isRecycled()) remoteBitmap.recycle();
                remoteBitmap = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            List<EmojiItem> items = generatedFusion == null
                    ? Collections.emptyList() : generatedFusion;
            int hash = 0;
            for (EmojiItem item : items) hash = 31 * hash + item.emoji.hashCode();
            int[] colors = palettes[(hash & 0x7fffffff) % palettes.length];
            backgroundPaint.setShader(new LinearGradient(
                    0, 0, width, height, colors[0], colors[1], Shader.TileMode.CLAMP));
            bounds.set(0, 0, width, height);
            canvas.drawRoundRect(bounds, dp(20), dp(20), backgroundPaint);
            backgroundPaint.setShader(null);
            canvas.drawCircle(width * 0.13f, height * 0.19f, dp(3), sparklePaint);
            canvas.drawCircle(width * 0.85f, height * 0.78f, dp(5), sparklePaint);
            canvas.drawCircle(width * 0.79f, height * 0.16f, dp(3), sparklePaint);

            if (loading) {
                drawMessage(canvas, "Carregando adesivo do Emoji Kitchen…", width, height);
                return;
            }
            if (items.size() != 2) {
                drawMessage(canvas, "Escolha dois emojis para começar", width, height);
                return;
            }
            if (remoteBitmap != null && !remoteBitmap.isRecycled()) {
                float side = Math.min(width, height) * 0.78f;
                bounds.set((width-side)/2f, (height-side)/2f,
                        (width+side)/2f, (height+side)/2f);
                canvas.drawBitmap(remoteBitmap, null, bounds, imagePaint);
                return;
            }

            if (unavailable || downloadFailed) {
                drawUnavailable(canvas, width, height);
            } else {
                drawMessage(canvas, "Preparando adesivo do Emoji Kitchen…", width, height);
            }
        }

        private void drawUnavailable(Canvas canvas, float width, float height) {
            List<EmojiItem> items = generatedFusion == null
                    ? Collections.emptyList() : generatedFusion;
            if (items.size() == 2) {
                Paint emojiPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
                emojiPaint.setTypeface(emojiTypeface);
                emojiPaint.setTextAlign(Paint.Align.CENTER);
                emojiPaint.setTextSize(dp(82));
                emojiPaint.setShadowLayer(dp(10), 0, dp(5), 0x66000000);

                canvas.save();
                canvas.rotate(-13f, width * 0.43f, height * 0.48f);
                canvas.drawText(items.get(0).emoji, width * 0.43f, height * 0.57f, emojiPaint);
                canvas.restore();

                canvas.save();
                canvas.rotate(13f, width * 0.59f, height * 0.48f);
                canvas.drawText(items.get(1).emoji, width * 0.59f, height * 0.57f, emojiPaint);
                canvas.restore();

                Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
                title.setColor(Color.WHITE);
                title.setTextAlign(Paint.Align.CENTER);
                title.setTypeface(Typeface.DEFAULT_BOLD);
                title.setTextSize(dp(12));
                canvas.drawText(downloadFailed ? "PRÉVIA OFFLINE" : "FUSÃO ALTERNATIVA",
                        width / 2f, height * 0.84f, title);

                Paint detail = new Paint(Paint.ANTI_ALIAS_FLAG);
                detail.setColor(0xFFE4E8F5);
                detail.setTextAlign(Paint.Align.CENTER);
                detail.setTextSize(dp(10));
                canvas.drawText(downloadFailed
                                ? "A dupla existe; o download falhou"
                                : "Esta dupla não possui adesivo oficial",
                        width / 2f, height * 0.92f, detail);
                return;
            }
            drawMessage(canvas, "Escolha dois emojis para começar", width, height);
        }

        private void drawMessage(Canvas canvas, String value, float width, float height) {
            Paint messagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            messagePaint.setColor(0xEFFFFFFF);
            messagePaint.setTextAlign(Paint.Align.CENTER);
            messagePaint.setTextSize(dp(14));
            canvas.drawText(value, width/2f, height/2f, messagePaint);
        }
    }

    private static final class EmojiKitchenCombo {
        final String leftEmoji;
        final String rightEmoji;
        final String date;

        EmojiKitchenCombo(String leftEmoji, String rightEmoji, String date) {
            this.leftEmoji = leftEmoji;
            this.rightEmoji = rightEmoji;
            this.date = date;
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
