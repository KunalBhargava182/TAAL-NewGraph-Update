package com.example.taalclient;

import android.content.Context;
import android.content.Intent;

import com.musediagnostics.taal.PreFilter;
import com.musediagnostics.taal.TaalRecorder;
import com.musediagnostics.taal.core.RecorderState;
import com.musediagnostics.taal.uikit.TaalPlayerActivity;
import com.musediagnostics.taal.uikit.TaalRecorderActivity;

/** A Java client written against the March 21, 2026 SDK: implements ONLY the 2 listener methods. */
public final class JavaClient {
    private JavaClient() {}

    public static String describe(Context context) {
        TaalRecorder recorder = new TaalRecorder(context);
        recorder.setPreFilter(PreFilter.LUNGS);
        recorder.setOnInfoListener(new TaalRecorder.OnInfoListener() {
            @Override public void onStateChange(RecorderState state) { }
            @Override public void onProgressUpdate(int sampleRate, int bufferSize, double timeStamp, float[] data) { }
        });
        Intent rec = TaalRecorderActivity.Companion.getIntent(context, "LUNGS", 5, 300);
        Intent play = TaalPlayerActivity.Companion.getIntent(context, "/x_filtered.wav");
        return rec.getStringExtra(TaalRecorderActivity.EXTRA_PRE_FILTER) + "/"
            + play.getStringExtra(TaalPlayerActivity.EXTRA_FILE_PATH) + "/"
            + TaalRecorderActivity.RESULT_FILE_PATH;
    }
}
