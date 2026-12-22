package com.musediagnostics.taal.uikit

import android.content.Context
import android.content.Intent

/**
 * New in v3: opens the Saved Recordings list directly (play / share / delete; play opens the
 * review screen).
 *
 * ```kotlin
 * startActivity(TaalSavedRecordingsActivity.getIntent(this))
 * ```
 */
class TaalSavedRecordingsActivity : TaalHostActivity() {

    companion object {
        @JvmStatic
        @JvmOverloads
        fun getIntent(context: Context, options: TaalUiOptions = TaalUiOptions()): Intent =
            TaalUiConfig.putInto(Intent(context, TaalSavedRecordingsActivity::class.java), options)
    }

    override val startDestinationId: Int get() = R.id.savedRecordingsFragment
}
