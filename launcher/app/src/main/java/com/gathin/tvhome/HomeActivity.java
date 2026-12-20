package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The TV's home screen: a quiet one, in the style of Ansub/tv-detox. A big clock, one or two rows of app
 * tiles, the TV's inputs and Settings, on a dark painted gradient. No ads, no rows of suggestions.
 *
 * WiiOS is not the home screen any more: it is an app like the others, the first tile here, and opens
 * (with its welcome screen) whenever it's picked. Its Back on the channel menu comes back here.
 *
 * Laid out for 1920x1080 and scaled to the screen. The apps are one row that scrolls sideways, WiiOS always
 * first. The Reorganize tile lets you pick up any other app and carry it anywhere along the row; hold OK
 * (or press Menu) on an app to remove it; the Add app tile puts any installed app on the screen.
 */
public class HomeActivity extends Activity {
    static final String PREFS = "home";
    private static final String KEY_APPS = "apps", KEY_WALLPAPER = "wallpaper";
    /** The WiiOS tile's key in the saved list (the others are package names). */
    static final String WIIOS = "wiios";

    private static final int DESIGN_WIDTH = 1920;
    private static final int MARGIN = 96, GAP = 36, RADIUS = 26, PER_ROW = 6, MAX_INPUTS = 4;
    private static final int ROW1_TOP = 604, ROW_STEP = 224;
    private static final int TILE_W = (DESIGN_WIDTH - 2 * MARGIN - (PER_ROW - 1) * GAP) / PER_ROW;
    private static final int TILE_H = TILE_W * 9 / 16;
    private static final int GLASS = 0x13FFFFFF, GLASS_FOCUSED = 0x38FFFFFF, GLASS_STROKE = 0x17FFFFFF;
    private static final int BANNER_BG = 0xFF1E1A1C;

    /** Painted wallpapers: top, middle and bottom of the gradient, then two soft glows. */
    private static final int[][] WALLPAPERS = {
            {0xFF15100F, 0xFF0A0809, 0xFF050405, 0x36FF8048, 0x2EAA3C8C},   // Dusk
            {0xFF0E1220, 0xFF080A12, 0xFF040509, 0x303C6EFF, 0x2A2AB4C8},   // Night
            {0xFF0F1510, 0xFF080C09, 0xFF040604, 0x2E5AC878, 0x24C8B43C},   // Forest
            {0xFF161616, 0xFF0C0C0C, 0xFF060606, 0x1EFFFFFF, 0x12FFFFFF},   // Graphite
    };
    private static final int[] WALLPAPER_NAMES = {
            R.string.home_wp_dusk, R.string.home_wp_night, R.string.home_wp_forest, R.string.home_wp_graphite,
    };

    private float scale = 1f;
    private SharedPreferences prefs;
    private FrameLayout root;
    private ScrollView scroll;
    private LinearLayout page;
    /** The app row, which scrolls sideways. */
    private HorizontalScrollView appScroll;
    private LinearLayout appRow;
    private LinearLayout bottomRow;
    /** Reorganize mode: OK picks up an app instead of opening it. */
    private boolean organizing;
    private TextView organizeHint;
    /** The app tile being moved with the arrows, or null. */
    private View moving;
    /** The Add app panel while it's open. */
    private View addPanel;
    private ImageView network;
    private Typeface regular, semibold;
    private boolean resumed;
    private boolean appsDirty = true;
    /** Came here with the Home button (rather than back from something opened here). */
    private boolean cameAsHome;
    /** Key of the tile to focus after the next rebuild. */
    private String focusKey;

    private ConnectivityManager connectivity;
    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(Network n) {
            postNetwork();
        }

        @Override
        public void onLost(Network n) {
            postNetwork();
        }

        @Override
        public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            postNetwork();
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            appsDirty = true;
            if (resumed) build();
        }
    };

    /** One tile: an app, WiiOS, an input, Settings or Add app. */
    private static final class Tile {
        final String key;
        final String label;
        final Drawable banner;
        final Drawable icon;
        final Runnable open;
        /** On the editable app rows (move, remove). */
        final boolean editable;

        Tile(String key, String label, Drawable banner, Drawable icon, Runnable open, boolean editable) {
            this.key = key;
            this.label = label;
            this.banner = banner;
            this.icon = icon;
            this.open = open;
            this.editable = editable;
        }
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        scale = getResources().getDisplayMetrics().widthPixels / (float) DESIGN_WIDTH;
        regular = Typeface.create("sans-serif", Typeface.NORMAL);
        semibold = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        cameAsHome = isHomeIntent(getIntent());

        root = new FrameLayout(this);
        root.setBackground(new Wallpaper(wallpaper()));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setClipChildren(false);
        page.setClipToPadding(false);
        page.setPadding(0, 0, 0, px(MARGIN));
        scroll.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        connectivity = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageReceiver, packages, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(packageReceiver, packages);
        }
        SystemSettings.applyDefaultSleep(this, Profiles.main(this));
        GoogleTvHomeService.enableOnce(this);
        RemoteServer.start(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        cameAsHome = isHomeIntent(intent);
        // Home pressed while already here: back to the top, on the first tile.
        if (resumed && cameAsHome) {
            endOrganize();
            closeAddPanel();
            scroll.smoothScrollTo(0, 0);
            if (appScroll != null) appScroll.smoothScrollTo(0, 0);
            View first = page.findViewWithTag(firstAppKey());
            if (first != null) first.requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        GoogleTvHomeService.backInWiiOS();
        boolean home = cameAsHome;
        cameAsHome = false;
        // WiiOS Settings → Change interface → ask at every power-on: the picker, once per boot.
        if (home && firstShowThisBoot() && Systems.offerAtStart(this)) {
            open(new Intent(this, SystemPickerActivity.class).putExtra(SystemPickerActivity.EXTRA_COUNTDOWN, true));
            return;
        }
        // Another interface was chosen in Choose an interface: Home goes straight on to it.
        if (home && Systems.forward(this)) return;
        FireTvHomeService.coverAmazonHome();
        if (DeviceProfile.fireTv()) {
            root.postDelayed(() -> { if (resumed) FireTvHomeService.menuShown(); }, 60);
            root.postDelayed(saveCover, 2500);
        }
        UpdateReceiver.ensureFireTvHome(this);
        if (appsDirty) build();
        try {
            connectivity.registerDefaultNetworkCallback(networkCallback);
        } catch (RuntimeException ignored) {
            // no callback: the icon shows what it showed at the last build
        }
        updateNetwork();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        endOrganize();
        FireTvHomeService.menuHidden();
        root.removeCallbacks(saveCover);
        try {
            connectivity.unregisterNetworkCallback(networkCallback);
        } catch (RuntimeException ignored) {
            // was never registered
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(packageReceiver);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Home has nowhere to go back to.
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f != null && f.getTag() instanceof String) {
                f.performLongClick();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    /** True the first time Home shows after the TV boots (the process may be killed and restarted in between). */
    private boolean firstShowThisBoot() {
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        if (boot < 0 || prefs.getInt("shown_boot", -1) == boot) return false;
        prefs.edit().putInt("shown_boot", boot).apply();
        return true;
    }

    private static boolean isHomeIntent(Intent i) {
        return i != null && i.hasCategory(Intent.CATEGORY_HOME);
    }

    // ---------------------------------------------------------------------------------------------
    // Building the screen

    private void build() {
        appsDirty = false;
        String keep = focusKey;
        if (keep == null) {
            View f = getCurrentFocus();
            if (f != null && f.getTag() instanceof String) keep = (String) f.getTag();
        }
        focusKey = null;

        moving = null;
        organizing = false;
        List<Tile> apps = appTiles();
        List<Tile> bottom = bottomTiles();

        page.removeAllViews();
        page.addView(header(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(ROW1_TOP)));
        // The apps: one row, as long as it needs to be, scrolling sideways. The inputs and buttons below
        // scroll the same way when there are more than fit.
        appRow = row(apps);
        appScroll = scrolling(appRow);
        page.addView(appScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(ROW_STEP)));
        bottomRow = row(bottom);
        page.addView(scrolling(bottomRow), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(ROW_STEP)));

        View target = keep == null ? null : page.findViewWithTag(keep);
        if (target == null && !apps.isEmpty()) target = page.findViewWithTag(apps.get(0).key);
        if (target == null && !bottom.isEmpty()) target = page.findViewWithTag(bottom.get(0).key);
        if (target != null) target.requestFocus();
    }

    /**
     * A row that scrolls sideways. It spans the whole screen, so a focused tile at either end can grow without
     * being cut off; the margin is the row's own padding. Tiles past the edge fade out, and scrolling keeps
     * that much room beside the focused one.
     */
    private HorizontalScrollView scrolling(LinearLayout row) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        hs.setFadingEdgeLength(px(MARGIN));
        row.setPadding(px(MARGIN), 0, px(MARGIN - GAP), 0);
        hs.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(ROW_STEP)));
        return hs;
    }

    /** Clock, date and the network icon. */
    private View header() {
        FrameLayout h = new FrameLayout(this);
        h.setClipChildren(false);
        h.setPadding(px(MARGIN), 0, px(MARGIN), 0);

        TextClock date = new TextClock(this);
        String datePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM");
        date.setFormat12Hour(datePattern);
        date.setFormat24Hour(datePattern);
        date.setTypeface(regular);
        date.setTextColor(0xA8FFFFFF);
        date.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(30));
        date.setIncludeFontPadding(false);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = px(82);
        h.addView(date, dlp);

        TextClock time = new TextClock(this);
        // No AM/PM: the clock is big enough to read the time of day from the room.
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTypeface(semibold);
        time.setTextColor(0xFFFFFFFF);
        time.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(176));
        time.setLetterSpacing(-0.028f);
        time.setFontFeatureSettings("tnum");
        time.setIncludeFontPadding(false);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(126);
        tlp.leftMargin = -px(8);
        h.addView(time, tlp);

        organizeHint = new TextView(this);
        organizeHint.setText(R.string.home_reorganize_hint);
        organizeHint.setTypeface(regular);
        organizeHint.setTextColor(0xE0FFFFFF);
        organizeHint.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(28));
        organizeHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        hlp.bottomMargin = px(40);
        h.addView(organizeHint, hlp);

        network = new ImageView(this);
        network.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(px(40), px(40), Gravity.END | Gravity.TOP);
        nlp.topMargin = px(76);
        h.addView(network, nlp);
        updateNetwork();
        return h;
    }

    private LinearLayout row(List<Tile> tiles) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        for (Tile t : tiles) {
            // The same gap after every tile, so a tile can be moved to any place in the row as it is.
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(TILE_W), px(ROW_STEP));
            lp.rightMargin = px(GAP);
            row.addView(cell(t), lp);
        }
        return row;
    }

    /** A tile and, under it, its name while it has focus (banner tiles carry no name of their own). */
    private View cell(Tile t) {
        FrameLayout cell = new FrameLayout(this);
        cell.setClipChildren(false);

        FrameLayout tile = new FrameLayout(this);
        tile.setTag(t.key);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setContentDescription(t.label);
        final float radius = px(RADIUS);
        GradientDrawable glass = null;
        if (t.banner != null) {
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageDrawable(t.banner);
            tile.setBackgroundColor(BANNER_BG);
            tile.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            tile.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline outline) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            tile.setClipToOutline(true);
        } else {
            glass = new GradientDrawable();
            glass.setCornerRadius(radius);
            glass.setColor(GLASS);
            glass.setStroke(Math.max(1, px(2)), GLASS_STROKE);
            tile.setBackground(glass);
            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setGravity(Gravity.CENTER);
            inner.setPadding(px(16), 0, px(16), 0);
            if (t.icon != null) {
                ImageView icon = new ImageView(this);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setImageDrawable(t.icon);
                inner.addView(icon, new LinearLayout.LayoutParams(px(64), px(64)));
            }
            TextView label = new TextView(this);
            label.setText(t.label);
            label.setTypeface(regular);
            label.setTextColor(0xE0FFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(24));
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = px(12);
            inner.addView(label, llp);
            tile.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        cell.addView(tile, new FrameLayout.LayoutParams(px(TILE_W), px(TILE_H)));

        TextView caption = null;
        if (t.banner != null) {
            caption = new TextView(this);
            caption.setText(t.label);
            caption.setTypeface(regular);
            caption.setTextColor(0xE0FFFFFF);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(24));
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER_HORIZONTAL);
            caption.setAlpha(0f);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = px(TILE_H + 22);
            cell.addView(caption, clp);
        }

        final GradientDrawable bg = glass;
        final TextView cap = caption;
        tile.setOnFocusChangeListener((v, has) -> {
            v.animate().cancel();
            v.animate()
                    .scaleX(has ? 1.1f : 1f).scaleY(has ? 1.1f : 1f)
                    .translationZ(has ? px(26) : 0)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(1.8f))
                    .setUpdateListener(bg == null ? null : a -> {
                        // Glass brightens on focus and dims again when focus leaves.
                        float f = a.getAnimatedFraction();
                        bg.setColor(blend(GLASS, GLASS_FOCUSED, has ? f : 1f - f));
                    })
                    .start();
            if (cap != null) cap.animate().alpha(has ? 1f : 0f).setDuration(180).start();
        });
        tile.setOnClickListener(v -> t.open.run());
        tile.setOnLongClickListener(v -> {
            if (t.editable) tileOptions(t);
            return true;
        });
        return cell;
    }

    // ---------------------------------------------------------------------------------------------
    // What's on it

    /** Installed apps that can be tiles, by package: TV entries first, so an app's banner wins. */
    private Map<String, Tile> installedApps() {
        PackageManager pm = getPackageManager();
        Set<String> hidden = new HashSet<>(Arrays.asList(getResources().getStringArray(R.array.hidden_apps)));
        Map<String, Tile> out = new LinkedHashMap<>();
        for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            List<ResolveInfo> found;
            try {
                found = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0);
            } catch (RuntimeException e) {
                continue;
            }
            for (ResolveInfo ri : found) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || hidden.contains(pkg) || out.containsKey(pkg)) continue;
                CharSequence l = ri.loadLabel(pm);
                String label = l == null ? pkg : l.toString();
                Drawable banner = null;
                try {
                    banner = ri.activityInfo.loadBanner(pm);
                    if (banner == null) banner = pm.getApplicationBanner(pkg);
                } catch (RuntimeException | PackageManager.NameNotFoundException ignored) {
                    // icon tile instead
                }
                Drawable icon = banner != null ? null : ri.loadIcon(pm);
                final boolean tv = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category);
                out.put(pkg, new Tile(pkg, label, banner, icon, () -> openApp(pkg, tv), true));
            }
        }
        return out;
    }

    private Tile wiiosTile() {
        // Always the first tile: it can't be moved or removed.
        return new Tile(WIIOS, getString(R.string.app_name), getDrawable(R.drawable.banner), null, this::openWiiOS, false);
    }

    /**
     * WiiOS, then the saved order, or until one is saved the usual streaming apps that are installed, then
     * other TV apps, up to a screen's width.
     */
    private List<String> appKeys(Map<String, Tile> installed) {
        String saved = prefs.getString(KEY_APPS, null);
        List<String> keys = new ArrayList<>();
        keys.add(WIIOS);
        if (saved != null) {
            for (String k : saved.split(",")) {
                if (k.isEmpty() || keys.contains(k)) continue;
                if (installed.containsKey(k)) keys.add(k);
            }
            return keys;
        }
        for (String pkg : getResources().getStringArray(R.array.dock_apps)) {
            if (keys.size() >= PER_ROW) break;
            if (installed.containsKey(pkg) && !keys.contains(pkg)) keys.add(pkg);
        }
        for (Tile t : installed.values()) {
            if (keys.size() >= PER_ROW) break;
            if (t.banner != null && !keys.contains(t.key)) keys.add(t.key);
        }
        return keys;
    }

    private List<Tile> appTiles() {
        Map<String, Tile> installed = installedApps();
        List<Tile> out = new ArrayList<>();
        for (String k : appKeys(installed)) out.add(k.equals(WIIOS) ? wiiosTile() : installed.get(k));
        return out;
    }

    private String firstAppKey() {
        List<String> keys = appKeys(installedApps());
        return keys.isEmpty() ? "settings" : keys.get(0);
    }

    /** The TV's inputs (on a TV), Settings and Add app. */
    private List<Tile> bottomTiles() {
        List<Tile> out = new ArrayList<>();
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim != null) {
            List<TvInputInfo> inputs;
            try {
                inputs = new ArrayList<>(tim.getTvInputList());
            } catch (RuntimeException e) {
                inputs = Collections.emptyList();
            }
            Set<String> ids = new HashSet<>();
            for (TvInputInfo info : inputs) ids.add(info.getId());
            Collections.sort(inputs, (a, b) -> {
                boolean ha = a.getType() == TvInputInfo.TYPE_HDMI, hb = b.getType() == TvInputInfo.TYPE_HDMI;
                if (ha != hb) return ha ? -1 : 1;
                return String.valueOf(a.loadLabel(this)).compareToIgnoreCase(String.valueOf(b.loadLabel(this)));
            });
            for (TvInputInfo info : inputs) {
                if (out.size() >= MAX_INPUTS) break;
                if (!info.isPassthroughInput() || info.isHidden(this)) continue;
                if (info.getParentId() != null && ids.contains(info.getParentId())) continue;
                CharSequence custom = info.loadCustomLabel(this);
                CharSequence l = custom != null && custom.length() > 0 ? custom : info.loadLabel(this);
                String label = l == null ? info.getId() : l.toString();
                final String id = info.getId();
                out.add(new Tile("input:" + id, label, null, icon(R.drawable.ic_input), () -> openInput(id), false));
            }
        }
        out.add(new Tile("settings", getString(R.string.home_settings_tile), null, icon(R.drawable.ic_settings),
                this::homeSettings, false));
        out.add(new Tile("reorganize", getString(R.string.home_reorganize), null, icon(R.drawable.ic_reorganize),
                this::startOrganize, false));
        out.add(new Tile("add", getString(R.string.home_add_app), null, icon(R.drawable.ic_add),
                this::addApp, false));
        return out;
    }

    private Drawable icon(int res) {
        Drawable d = getDrawable(res);
        if (d != null) {
            d = d.mutate();
            d.setTint(0xE0FFFFFF);
        }
        return d;
    }

    // ---------------------------------------------------------------------------------------------
    // Opening things

    private void open(Intent intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private void openApp(String pkg, boolean tv) {
        PackageManager pm = getPackageManager();
        Intent i = tv ? pm.getLeanbackLaunchIntentForPackage(pkg) : null;
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            return;
        }
        GoogleTvHomeService.openedFromWiiOS();
        open(i);
    }

    /** WiiOS, as if from its tile in the TV's app row: the welcome screen, then the channel menu. */
    private void openWiiOS() {
        open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setClass(this, WiiMenuActivity.class));
    }

    private void openInput(String inputId) {
        Uri uri = TvContract.buildChannelUriForPassthroughInput(inputId);
        open(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel"));
    }

    // ---------------------------------------------------------------------------------------------
    // Editing

    private List<String> currentKeys() {
        return appKeys(installedApps());
    }

    private void saveKeys(List<String> keys) {
        prefs.edit().putString(KEY_APPS, TextUtils.join(",", keys)).apply();
    }

    /** Hold OK on an app (not WiiOS): take it off, or the app's info. Moving is the Reorganize tile's. */
    private void tileOptions(Tile t) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.home_remove));
        actions.add(() -> {
            List<String> k = currentKeys();
            int i = k.indexOf(t.key);
            k.remove(t.key);
            saveKeys(k);
            if (!k.isEmpty()) focusKey = k.get(Math.max(0, Math.min(i, k.size() - 1)));
            build();
        });
        labels.add(getString(R.string.home_app_info));
        actions.add(() -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", t.key, null))));
        choose(t.label, labels, actions);
    }

    /**
     * The Reorganize tile: the app row only, WiiOS and the row below dimmed and out of reach. OK picks up the
     * app in focus (see startMove), Back leaves.
     */
    private void startOrganize() {
        if (appRow == null || appRow.getChildCount() < (WIIOS.equals(keyAt(0)) ? 3 : 2)) {
            Toast.makeText(this, R.string.home_reorganize_none, Toast.LENGTH_SHORT).show();
            return;
        }
        organizing = true;
        organizeHint.setVisibility(View.VISIBLE);
        bottomRow.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        bottomRow.animate().alpha(0.35f).setDuration(180).start();
        if (WIIOS.equals(keyAt(0))) tileAt(0).setFocusable(false);
        View first = tileAt(WIIOS.equals(keyAt(0)) ? 1 : 0);
        if (first != null) first.requestFocus();
        organizeLook(null);
    }

    private void endOrganize() {
        endMove();
        if (!organizing) return;
        organizing = false;
        if (organizeHint != null) organizeHint.setVisibility(View.GONE);
        if (bottomRow != null) {
            bottomRow.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            bottomRow.animate().alpha(1f).setDuration(180).start();
        }
        if (appRow != null && appRow.getChildCount() > 0) tileAt(0).setFocusable(true);
        organizeLook(null);
    }

    /**
     * How the app row looks: all there normally; WiiOS dimmed while reorganizing; and while an app is carried,
     * that one lifted and the rest dimmed.
     */
    private void organizeLook(View lifted) {
        if (appRow == null) return;
        for (int i = 0; i < appRow.getChildCount(); i++) {
            View cell = appRow.getChildAt(i);
            boolean fixed = WIIOS.equals(keyAt(i));
            float alpha = lifted != null ? (cell == lifted ? 1f : 0.35f) : (organizing && fixed ? 0.35f : 1f);
            cell.animate().alpha(alpha).translationY(cell == lifted ? -px(22) : 0).setDuration(180).start();
        }
    }

    /** Picks up the app: it lifts above the row with a white outline and follows ◀ ▶ until OK or Back. */
    private void startMove(View tile) {
        // Only an app in the app row, and never WiiOS.
        if (tile == null || WIIOS.equals(tile.getTag()) || !(tile.getParent() instanceof View)
                || ((View) tile.getParent()).getParent() != appRow) return;
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(px(RADIUS));
        outline.setStroke(Math.max(2, px(4)), 0xFFFFFFFF);
        tile.setForeground(outline);
        moving = tile;
        organizeLook((View) tile.getParent());
    }

    /** Puts the app down where it is (still reorganizing). */
    private void endMove() {
        if (moving == null) return;
        moving.setForeground(null);
        moving = null;
        organizeLook(null);
    }

    private View tileAt(int index) {
        View cell = appRow.getChildAt(index);
        return cell instanceof ViewGroup ? ((ViewGroup) cell).getChildAt(0) : null;
    }

    /** One place left or right; never in front of WiiOS. Saved at once. */
    private void shift(int by) {
        View cell = (View) moving.getParent();
        int i = appRow.indexOfChild(cell);
        int j = i + by;
        int first = WIIOS.equals(keyAt(0)) ? 1 : 0;
        if (i < 0 || j < first || j >= appRow.getChildCount()) return;
        appRow.removeViewAt(i);
        appRow.addView(cell, j);
        moving.requestFocus();
        List<String> keys = new ArrayList<>();
        for (int k = 0; k < appRow.getChildCount(); k++) keys.add(keyAt(k));
        saveKeys(keys);
    }

    /** The key of the app row's tile at this place. */
    private String keyAt(int index) {
        View tile = tileAt(index);
        return tile != null && tile.getTag() instanceof String ? (String) tile.getTag() : "";
    }

    /** The row (app row or bottom row) a tile is in, or null. */
    private static View rowOf(View tile) {
        if (tile == null || !(tile.getParent() instanceof View)) return null;
        Object row = ((View) tile.getParent()).getParent();
        return row instanceof View ? (View) row : null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        // The Add app panel: Back closes it; the Menu key has nothing to offer there.
        if (addPanel != null) {
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_ESCAPE) {
                if (event.getAction() == KeyEvent.ACTION_UP) closeAddPanel();
                return true;
            }
            if (code == KeyEvent.KEYCODE_MENU) return true;
        }
        // ◀ ▶ stay in their row: at either end they stop, instead of jumping to a tile in the other row.
        if (moving == null && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            View f = getCurrentFocus();
            View row = rowOf(f);
            if (row != null) {
                View next = f.focusSearch(code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : View.FOCUS_RIGHT);
                if (next == null || rowOf(next) != row) return true;
            }
        }
        if (!organizing) return super.dispatchKeyEvent(event);
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (moving == null) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_MENU:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A:
                    // On release, and never opening the app: here OK picks it up.
                    if (!down) startMove(getCurrentFocus());
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_BUTTON_B:
                case KeyEvent.KEYCODE_ESCAPE:
                    if (!down) endOrganize();
                    return true;
                default:
                    return super.dispatchKeyEvent(event);
            }
        }
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) shift(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) shift(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_MENU:
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                // Puts it down on release, so the same press can't also open the app.
                if (!down) endMove();
                return true;
            default:
                return super.dispatchKeyEvent(event);
        }
    }

    /** Add app: anything installed that isn't on the screen yet. It goes to the end of the row. */
    private void addApp() {
        Map<String, Tile> installed = installedApps();
        List<String> keys = appKeys(installed);
        List<Tile> missing = new ArrayList<>();
        for (Tile t : installed.values()) if (!keys.contains(t.key)) missing.add(t);
        if (missing.isEmpty()) {
            Toast.makeText(this, R.string.home_all_added, Toast.LENGTH_SHORT).show();
            return;
        }
        Collections.sort(missing, (a, b) -> a.label.compareToIgnoreCase(b.label));
        showAddPanel(missing);
    }

    /**
     * The Add app panel, over the whole screen in Home's own look: a title, then every app that isn't on Home
     * as a frosted tile with its logo and name, six to a row, scrolling down. OK adds one, Back closes.
     */
    private void showAddPanel(List<Tile> missing) {
        closeAddPanel();
        PackageManager pm = getPackageManager();
        FrameLayout panel = new FrameLayout(this);
        // Home's own wallpaper, solid: a screen of its own rather than a veil over Home.
        panel.setBackground(new Wallpaper(wallpaper()));
        panel.setClickable(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);

        TextView title = new TextView(this);
        title.setText(R.string.home_add_app);
        title.setTypeface(semibold);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(64));
        title.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(80);
        tlp.leftMargin = px(MARGIN);
        column.addView(title, tlp);

        TextView hint = new TextView(this);
        hint.setText(R.string.home_add_hint);
        hint.setTypeface(regular);
        hint.setTextColor(0xA8FFFFFF);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(28));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = px(14);
        hlp.leftMargin = px(MARGIN);
        column.addView(hint, hlp);

        ScrollView list = new ScrollView(this);
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setVerticalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(px(64));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(px(MARGIN), px(40), px(MARGIN), px(MARGIN));
        LinearLayout row = null;
        for (int i = 0; i < missing.size(); i++) {
            if (i % PER_ROW == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = px(GAP);
                grid.addView(row, rlp);
            }
            Tile t = missing.get(i);
            // The app's own icon as its logo, on a frosted tile like Home's buttons.
            Drawable logo;
            try {
                logo = pm.getApplicationIcon(t.key);
            } catch (PackageManager.NameNotFoundException | RuntimeException e) {
                logo = t.icon != null ? t.icon : t.banner;
            }
            Tile pick = new Tile(t.key, t.label, null, logo, () -> addToHome(t.key), false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(px(TILE_W), px(TILE_H));
            if (i % PER_ROW > 0) clp.leftMargin = px(GAP);
            row.addView(cell(pick), clp);
        }
        list.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        panel.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Home behind it is out of reach while it's open.
        page.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        addPanel = panel;
        panel.setAlpha(0f);
        panel.animate().alpha(1f).setDuration(160).start();
        View first = grid.findViewWithTag(missing.get(0).key);
        if (first != null) first.requestFocus();
    }

    private void addToHome(String key) {
        List<String> k = currentKeys();
        if (!k.contains(key)) k.add(key);
        saveKeys(k);
        focusKey = key;
        closeAddPanel();
        build();
    }

    /** Closes the Add app panel, back on the Add app tile. */
    private void closeAddPanel() {
        if (addPanel == null) return;
        View panel = addPanel;
        addPanel = null;
        ((ViewGroup) panel).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        page.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        View add = page.findViewWithTag("add");
        if (add != null) add.requestFocus();
        panel.animate().alpha(0f).setDuration(140).withEndAction(() -> root.removeView(panel)).start();
    }

    /** The Settings tile: the TV's settings, the wallpaper and the interface picker. */
    private void homeSettings() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.home_tv_settings));
        actions.add(() -> {
            if (DeviceProfile.fireTv()) FireTvHomeService.allowAmazonUntilHome();
            open(new Intent(Settings.ACTION_SETTINGS));
        });
        labels.add(getString(R.string.home_wallpaper, getString(WALLPAPER_NAMES[wallpaperIndex()])));
        actions.add(() -> {
            int next = (wallpaperIndex() + 1) % WALLPAPERS.length;
            prefs.edit().putInt(KEY_WALLPAPER, next).apply();
            root.setBackground(new Wallpaper(WALLPAPERS[next]));
            homeSettings();
        });
        labels.add(getString(R.string.sys_tile));
        actions.add(() -> open(new Intent(this, SystemPickerActivity.class)));
        choose(getString(R.string.home_settings_tile), labels, actions);
    }

    private void choose(String title, List<String> labels, List<Runnable> actions) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    // ---------------------------------------------------------------------------------------------
    // Network icon

    private void postNetwork() {
        if (network != null) network.post(this::updateNetwork);
    }

    private void updateNetwork() {
        if (network == null || connectivity == null) return;
        NetworkCapabilities caps = null;
        try {
            Network n = connectivity.getActiveNetwork();
            caps = n == null ? null : connectivity.getNetworkCapabilities(n);
        } catch (RuntimeException ignored) {
            // shown as offline
        }
        boolean online = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        boolean wired = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        network.setImageDrawable(icon(wired ? R.drawable.ic_ethernet : R.drawable.ic_wifi));
        network.setAlpha(online ? 0.9f : 0.3f);
        network.setContentDescription(getString(online ? R.string.home_online : R.string.home_offline));
    }

    // ---------------------------------------------------------------------------------------------
    // Wallpaper

    private int wallpaperIndex() {
        int i = prefs.getInt(KEY_WALLPAPER, 0);
        return i >= 0 && i < WALLPAPERS.length ? i : 0;
    }

    private int[] wallpaper() {
        return WALLPAPERS[wallpaperIndex()];
    }

    /** The painted background: a dark vertical gradient with a warm glow top left and a cool one bottom right. */
    private static final class Wallpaper extends Drawable {
        private final int[] c;
        private final Paint base = new Paint(Paint.DITHER_FLAG);
        private final Paint glowA = new Paint(Paint.DITHER_FLAG);
        private final Paint glowB = new Paint(Paint.DITHER_FLAG);

        Wallpaper(int[] colors) {
            c = colors;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            base.setShader(new LinearGradient(0, 0, 0, h, new int[] {c[0], c[1], c[2]},
                    new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            glowA.setShader(new RadialGradient(w * 0.12f, h * 0.02f, w * 0.75f,
                    c[3], c[3] & 0x00FFFFFF, Shader.TileMode.CLAMP));
            glowB.setShader(new RadialGradient(w * 0.92f, h * 1.05f, w * 0.65f,
                    c[4], c[4] & 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.drawRect(b, base);
            canvas.drawRect(b, glowA);
            canvas.drawRect(b, glowB);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Fire TV: a picture of this screen for FireTvHomeService's cover, shown the instant Home is pressed.

    private final Runnable saveCover = () -> {
        if (!resumed || root.getWidth() == 0 || root.getHeight() == 0) return;
        Bitmap shot;
        try {
            shot = Bitmap.createBitmap(root.getWidth() / 2, root.getHeight() / 2, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(shot);
            c.scale(0.5f, 0.5f);
            root.draw(c);
        } catch (RuntimeException | OutOfMemoryError e) {
            return;
        }
        File dir = getCacheDir();
        new Thread(() -> {
            File tmp = new File(dir, FireTvHomeService.COVER_FILE + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                shot.compress(Bitmap.CompressFormat.JPEG, 85, out);
            } catch (IOException e) {
                return;
            } finally {
                shot.recycle();
            }
            if (tmp.renameTo(new File(dir, FireTvHomeService.COVER_FILE))) FireTvHomeService.coverSaved();
        }, "home-cover").start();
    };

    // ---------------------------------------------------------------------------------------------

    private int px(float v) {
        return Math.round(v * scale);
    }

    private static int blend(int from, int to, float f) {
        int a = (int) (((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * f));
        int r = (int) (((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * f));
        int g = (int) (((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * f));
        int b = (int) ((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
