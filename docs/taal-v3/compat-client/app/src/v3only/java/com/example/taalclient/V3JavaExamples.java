package com.example.taalclient;

import android.content.Context;
import android.content.Intent;
import java.util.Arrays;

import com.musediagnostics.taal.uikit.TaalRecorderActivity;
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity;
import com.musediagnostics.taal.uikit.TaalUiOptions;

/** The v3-only Java examples from the TAAL v3 integration guide. */
public final class V3JavaExamples {
    private V3JavaExamples() {}

    public static Intent recorder(Context context) {
        TaalUiOptions options = new TaalUiOptions.Builder()
                .preFilter("HEART")
                .listenButton(true)
                .filters(Arrays.asList("HEART", "PREGNANCY", "CUSTOM"))
                .build();
        return TaalRecorderActivity.getIntent(context, options);
    }

    public static Intent saved(Context context) {
        return TaalSavedRecordingsActivity.getIntent(context);
    }
}
