package com.android.launcher3.qsb;

import static com.android.launcher3.LauncherState.ALL_APPS;

import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import com.android.launcher3.Launcher;
import com.android.launcher3.LauncherPrefs;
import com.android.launcher3.R;
import com.android.launcher3.Reorderable;
import com.android.launcher3.Utilities;
import com.android.launcher3.anim.AnimatorListeners;
import com.android.launcher3.util.MultiTranslateDelegate;
import com.android.launcher3.views.ActivityContext;

public class QsbLayout extends FrameLayout implements Reorderable, SharedPreferences.OnSharedPreferenceChangeListener {

    /** Tapping the bar opens the drawer search (true) or the search app (false). */
    public static final String PREF_DOCK_SEARCH_LAUNCHER = "pref_dock_search_launcher";
    public static final boolean PREF_DOCK_SEARCH_LAUNCHER_DEFAULT = false;

    ImageView mAssistantIcon;
    ImageView mGoogleIcon;
    ImageView mLensIcon;
    ImageView mAiModeButton;
    Context mContext;

    private final MultiTranslateDelegate mTranslateDelegate = new MultiTranslateDelegate(this);
    private float mScaleForReorderBounce = 1f;

    public QsbLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
    }

    public QsbLayout(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mContext = context;
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mAssistantIcon = findViewById(R.id.mic_icon);
        mGoogleIcon = findViewById(R.id.g_icon);
        mLensIcon = findViewById(R.id.lens_icon);
        mAiModeButton = findViewById(R.id.ai_mode_button);
        setOnClickListener(view -> openSearch(mContext));

        if (Utilities.isGSAEnabled(mContext)) {
            enableLensIcon();
        }
        
        // Set the custom background drawable
        post(() -> {
            View parent = (View) getParent();
            if (parent != null) {
                QsbOuterDrawable customDrawable = new QsbOuterDrawable(mContext);
                parent.setBackground(customDrawable);
            }
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        LauncherPrefs.getPrefs(mContext).registerOnSharedPreferenceChangeListener(this);
        setIcons();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);

        setMeasuredDimension(width, height);

        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            if (child != null) {
                measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0);
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        LauncherPrefs.getPrefs(mContext).unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        // key is null after Editor.clear() on targets from R on
        if (LauncherPrefs.DOCK_MUSIC_SEARCH.getSharedPrefKey().equals(key)
                || LauncherPrefs.DOCK_THEME.getSharedPrefKey().equals(key)
                || PREF_DOCK_SEARCH_LAUNCHER.equals(key) || key == null) {
            setIcons();
        } else if (LauncherPrefs.QSB_OUTER_OPACITY.getSharedPrefKey().equals(key)) {
            // Update the drawable if it's already set
            View parent = (View) getParent();
            if (parent != null && parent.getBackground() instanceof QsbOuterDrawable) {
                ((QsbOuterDrawable) parent.getBackground()).updateOpacity();
            }
        }
    }

    private void setIcons() {
        boolean isThemed = LauncherPrefs.DOCK_THEME.get(mContext);
        boolean isMusicSearch = Utilities.isAiMusicSearchEnabled(mContext);
        boolean drawerSearch = usesDrawerSearch(mContext);

        if (isThemed) {
            mAssistantIcon.setImageResource(R.drawable.ic_mic_themed_revamped);
            mLensIcon.setImageResource(R.drawable.ic_lens_themed_revamped);
            mAiModeButton.setImageResource(isMusicSearch ? R.drawable.ic_music_themed_revamped : R.drawable.ic_ai_mode_themed_revamped);
        } else {
            mAssistantIcon.setImageResource(R.drawable.ic_mic_color_revamped);
            mLensIcon.setImageResource(R.drawable.ic_lens_color_revamped);
            mAiModeButton.setImageResource(isMusicSearch ? R.drawable.ic_music_color_revamped : R.drawable.ic_ai_mode_color_revamped);
        }
        mGoogleIcon.setImageResource(drawerSearch ? R.drawable.ic_allapps_search
                : isThemed ? R.drawable.ic_super_g_themed_revamped
                        : R.drawable.ic_super_g_color_revamped);
        setContentDescription(getResources().getText(drawerSearch
                ? R.string.zl_dock_search_apps_label : R.string.zl_dock_search_google_label));
    }

    /** Opens Google Search by default and preserves the user's explicit drawer preference. */
    public static void openSearch(Context context) {
        if (usesDrawerSearch(context) && openDrawerSearch(context)) return;
        if (Utilities.isGSAEnabled(context) && launchSearchActivity(context, Utilities.GSA_PACKAGE)) {
            return;
        }
        String searchPackage = Utilities.getSearchWidgetPackageName(context);
        if (searchPackage != null && !Utilities.GSA_PACKAGE.equals(searchPackage)
                && launchSearchActivity(context, searchPackage)) return;
        if (openDrawerSearch(context)) return;
        Toast.makeText(context, R.string.activity_not_found, Toast.LENGTH_SHORT).show();
    }

    static boolean usesDrawerSearch(Context context) {
        return LauncherPrefs.getPrefs(context).getBoolean(PREF_DOCK_SEARCH_LAUNCHER,
                PREF_DOCK_SEARCH_LAUNCHER_DEFAULT)
                && ActivityContext.lookupContextNoThrow(context) instanceof Launcher launcher
                && launcher.canOpenAllApps();
    }

    /**
     * Opens the app drawer with its search field focused, like the Pixel Search provider. False
     * when there is no drawer to open (the iOS drawer style), so the bar opens the search app.
     */
    private static boolean openDrawerSearch(Context context) {
        ActivityContext activityContext = ActivityContext.lookupContextNoThrow(context);
        if (!(activityContext instanceof Launcher launcher)) return false;
        if (!launcher.canOpenAllApps()) return false;
        try {
            launcher.getStateManager().goToState(ALL_APPS, true,
                    AnimatorListeners.forEndCallback((Boolean success) -> {
                        if (success && launcher.isInState(ALL_APPS)) {
                            launcher.getAppsView().getSearchUiManager().focusSearchField();
                        }
                    }));
            return true;
        } catch (RuntimeException e) {
            Log.w("QsbLayout", "drawer search failed, opening the search app", e);
            return false;
        }
    }

    private static boolean launchSearchActivity(Context context, String searchPackage) {
        if (tryStartSearch(context, new Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .setPackage(searchPackage))) return true;
        if (Utilities.GSA_PACKAGE.equals(searchPackage)
                && tryStartSearch(context, new Intent(Intent.ACTION_WEB_SEARCH)
                        .setPackage(searchPackage))) {
            return true;
        }
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(searchPackage);
        return (launch != null && tryStartSearch(context, launch))
                || tryStartSearch(context, new Intent(Intent.ACTION_VIEW).setPackage(searchPackage));
    }

    private static boolean tryStartSearch(Context context, Intent intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.d("QsbLayout", "Search activity unavailable for " + intent.getAction(), e);
            return false;
        }
    }

    private void enableLensIcon() {
        mLensIcon.setVisibility(View.VISIBLE);
        mLensIcon.setOnClickListener(view -> {
            Intent lensIntent = new Intent();
            lensIntent.setAction(Intent.ACTION_VIEW)
                    .setComponent(new ComponentName(Utilities.GSA_PACKAGE, Utilities.LENS_ACTIVITY))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setData(Uri.parse(Utilities.LENS_URI))
                    .putExtra("LensHomescreenShortcut", true);
            mContext.startActivity(lensIntent);
        });
    }

    @Override
    public MultiTranslateDelegate getTranslateDelegate() {
        return mTranslateDelegate;
    }

    @Override
    public void setReorderBounceScale(float scale) {
        mScaleForReorderBounce = scale;
        super.setScaleX(scale);
        super.setScaleY(scale);
    }

    @Override
    public float getReorderBounceScale() {
        return mScaleForReorderBounce;
    }

}
