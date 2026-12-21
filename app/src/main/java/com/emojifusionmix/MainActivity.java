package com.emojifusionmix;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(18, 13, 32);
    private static final int SURFACE = Color.rgb(34, 26, 53);
    private static final int TEXT_PRIMARY = Color.rgb(250, 247, 255);
    private static final int TEXT_MUTED = Color.rgb(183, 170, 205);
    private static final int ACCENT = Color.rgb(202, 177, 255);
    private static final int PAGE_SIZE = 112;
    private static final String ALL_GROUPS = "Todos";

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

    private Typeface emojiTypeface;
    private LinearLayout selectedSlots;
    private LinearLayout categoryRow;
    private GridView emojiGrid;
    private TextView resultTitle;
    private TextView selectionHint;
    private TextView loadMoreButton;
    private TextView copyButton;
    private EditText searchField;
    private FusionView fusionView;
    private EmojiAdapter emojiAdapter;
    private String activeGroup = ALL_GROUPS;
    private List<EmojiItem> generatedFusion;
    private int visibleLimit = PAGE_SIZE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        enterImmersiveMode();

        try {
            emojiTypeface = Typeface.createFromAsset(getAssets(), "NotoColorEmoji.ttf");
            loadEmojiCatalog();
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("Não foi possível carregar os emojis offline.", error);
        }

        setContentView(createScreen());
        refreshSelection();
        refreshCategories();
        refreshEmojiGrid();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enterImmersiveMode();
        }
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

        TextView subtitle = text("Combine de 2 a 4 emojis e crie uma mistura visual.", 14, TEXT_MUTED, false);
        subtitle.setPadding(0, dp(5), 0, dp(20));
        content.addView(subtitle);

        content.addView(sectionTitle("Sua mistura", "ESCOLHA ATÉ 4"));
        selectedSlots = new LinearLayout(this);
        selectedSlots.setGravity(Gravity.CENTER_VERTICAL);
        selectedSlots.setPadding(0, dp(12), 0, dp(4));
        content.addView(selectedSlots);

        selectionHint = text("Selecione no mínimo 2 emojis para criar.", 12, TEXT_MUTED, false);
        selectionHint.setPadding(0, dp(4), 0, dp(12));
        content.addView(selectionHint);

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

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView createButton = actionButton("Criar fusão", ACCENT, BACKGROUND);
        createButton.setOnClickListener(view -> createFusion());
        actions.addView(createButton, new LinearLayout.LayoutParams(0, dp(50), 1f));

        TextView clearButton = actionButton("Limpar", SURFACE, TEXT_PRIMARY);
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(dp(96), dp(50));
        clearParams.leftMargin = dp(10);
        actions.addView(clearButton, clearParams);
        clearButton.setOnClickListener(view -> clearSelection());
        content.addView(actions);

        resultTitle = text("Sua criação aparecerá aqui", 13, TEXT_MUTED, true);
        resultTitle.setGravity(Gravity.CENTER);
        resultTitle.setPadding(0, dp(14), 0, 0);
        content.addView(resultTitle);

        copyButton = text("Copiar emojis", 13, ACCENT, true);
        copyButton.setGravity(Gravity.CENTER);
        copyButton.setPadding(0, dp(8), 0, dp(18));
        copyButton.setVisibility(View.GONE);
        copyButton.setOnClickListener(view -> copyFusion());
        content.addView(copyButton);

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
        resultTitle.setText("Sua criação aparecerá aqui");
        copyButton.setVisibility(View.GONE);
        refreshSelection();
    }

    private void createFusion() {
        if (selected.size() < 2 || selected.size() > 4) {
            Toast.makeText(this, "Escolha de 2 a 4 emojis para criar a fusão.", Toast.LENGTH_SHORT).show();
            return;
        }
        generatedFusion = new ArrayList<>(selected);
        fusionView.invalidate();
        resultTitle.setText("Fusão visual criada com " + selected.size() + " emojis");
        copyButton.setVisibility(View.VISIBLE);
    }

    private void clearSelection() {
        selected.clear();
        generatedFusion = null;
        resultTitle.setText("Sua criação aparecerá aqui");
        copyButton.setVisibility(View.GONE);
        refreshSelection();
    }

    private void copyFusion() {
        if (generatedFusion == null || generatedFusion.size() < 2) {
            return;
        }
        StringBuilder output = new StringBuilder();
        for (EmojiItem item : generatedFusion) {
            output.append(item.emoji);
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Emoji Fusion Mix", output));
        Toast.makeText(this, "Emojis copiados!", Toast.LENGTH_SHORT).show();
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
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            List<EmojiItem> items = generatedFusion == null ? selected : generatedFusion;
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
                positions = new float[][]{{0.36f, 0.5f}, {0.64f, 0.5f}};
            } else if (items.size() == 3) {
                positions = new float[][]{{0.32f, 0.39f}, {0.68f, 0.39f}, {0.5f, 0.69f}};
            } else {
                positions = new float[][]{{0.34f, 0.35f}, {0.66f, 0.35f}, {0.34f, 0.68f}, {0.66f, 0.68f}};
            }

            float radius = items.size() == 4 ? dp(33) : dp(41);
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
