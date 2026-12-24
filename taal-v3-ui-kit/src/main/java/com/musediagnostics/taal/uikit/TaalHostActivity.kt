package com.musediagnostics.taal.uikit

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.fragment.NavHostFragment

/**
 * Shared base of [TaalRecorderActivity], [TaalPlayerActivity] and [TaalSavedRecordingsActivity].
 * Not meant to be used or subclassed directly — launch one of those three instead.
 *
 * All screens live in one navigation graph; each entry activity only chooses which screen opens
 * first and with which arguments. Once a recording has been saved, the activity's result becomes
 * RESULT_OK + [TaalRecorderActivity.RESULT_FILE_PATH] (delivered when the activity finishes).
 */
abstract class TaalHostActivity internal constructor() : AppCompatActivity() {

    /** Navigation destination id of the first screen. */
    internal abstract val startDestinationId: Int

    /** Arguments for the first screen, or null. */
    internal open fun startDestinationArgs(): Bundle? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // An activity's result is not kept across a rotation, so put it back.
        savedInstanceState?.getString(STATE_SAVED_PATH)?.let { onRecordingSaved(it) }
        setContentView(R.layout.tuk_activity_taal_host)
        applySystemBarInsets()

        // The graph is set in code (no app:navGraph), so it must be set again every time the
        // activity is created, including after a rotation (the full-screen heart chart turns the
        // screen to landscape and back). The NavController restores its saved back stack when the
        // graph is set, so the user stays on the same screen. Without this, Back after the
        // full-screen chart crashed with "No current destination found".
        val navHost = (supportFragmentManager.findFragmentById(R.id.taalNavHost) as? NavHostFragment)
            ?: NavHostFragment().also {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.taalNavHost, it)
                    .setPrimaryNavigationFragment(it)
                    .commitNow()
            }
        val controller = navHost.navController
        val graph = controller.navInflater.inflate(R.navigation.tuk_nav_taal)
        graph.setStartDestination(startDestinationId)
        controller.setGraph(graph, startDestinationArgs())
    }

    /**
     * Keeps every TAAL screen clear of the status bar, navigation bar, display cutout and
     * keyboard. Needed when the client app targets SDK 35+ (Android 15+ draws apps edge to edge,
     * Android 16 with target 36+ always does). On older targets the system already insets the
     * content, so the padding here is 0 and nothing changes. When a screen hides the bars
     * (full-screen segmentation chart) the bar insets become 0, so it still fills the screen.
     */
    private fun applySystemBarInsets() {
        val root = findViewById<android.view.View>(R.id.taalNavHost)
        // Target 34 and lower: the navigation bar is drawn by the system and stayed black, so
        // the dark buttons asked for below were hard to see. Make it white like the status bar.
        // Android 8.1+ only (dark nav buttons need API 27); target 35+ ignores the colour.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.WHITE
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            // A screen that hides the bars (the full-screen heart chart) gets the whole screen,
            // camera cut-out included; otherwise the cut-out area showed as a white strip.
            if (!insets.isVisible(WindowInsetsCompat.Type.statusBars())) {
                v.setPadding(0, 0, 0, 0)
                return@setOnApplyWindowInsetsListener WindowInsetsCompat.CONSUMED
            }
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }
    }

    /** Called by the save screen once both files are in filesDir/saved/. */
    internal fun onRecordingSaved(filteredWavPath: String) {
        lastSavedPath = filteredWavPath
        setResult(RESULT_OK, Intent().putExtra(TaalRecorderActivity.RESULT_FILE_PATH, filteredWavPath))
    }

    private var lastSavedPath: String? = null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastSavedPath?.let { outState.putString(STATE_SAVED_PATH, it) }
    }

    private companion object {
        const val STATE_SAVED_PATH = "com.musediagnostics.taal.uikit.SAVED_PATH"
    }

    /** Settings for this flow, from the launch intent. */
    internal val uiConfig: TaalUiConfig by lazy { TaalUiConfig.from(this) }
}
