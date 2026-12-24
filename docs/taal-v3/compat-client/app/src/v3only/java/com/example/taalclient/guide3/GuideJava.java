// Java code from TAAL_SDK_Integration_Guide_v3.0.0 sections 11-15.
package com.example.taalclient.guide3;

import android.content.Context;
import android.content.Intent;
import com.musediagnostics.taal.uikit.TaalPlayerActivity;
import com.musediagnostics.taal.uikit.TaalRecorderActivity;
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity;
import com.musediagnostics.taal.uikit.TaalUiOptions;
import com.musediagnostics.taal.utils.SurrUtils;
import java.util.Arrays;

public class GuideJava {
    public static void all(Context context, String filePath) {
        SurrUtils.ConnectionStatus status = SurrUtils.INSTANCE.isTaalDeviceConnected(context);
        if (status == SurrUtils.ConnectionStatus.CONNECTED) { }

        Intent intent = TaalRecorderActivity.Companion.getIntent(context, "HEART", 5, 300);
        TaalUiOptions options = new TaalUiOptions.Builder()
                .preFilter("HEART")
                .listenButton(true)
                .filters(Arrays.asList("HEART", "PREGNANCY", "CUSTOM"))
                .build();
        Intent intent2 = TaalRecorderActivity.getIntent(context, options);
        TaalUiOptions o2 = new TaalUiOptions.Builder().preFilter("LUNGS").cleanGraph(false).build();

        Intent p1 = TaalPlayerActivity.Companion.getIntent(context, filePath);
        Intent p2 = TaalPlayerActivity.getIntent(context, filePath, options);
        Intent s1 = TaalSavedRecordingsActivity.getIntent(context);
        Intent s2 = TaalSavedRecordingsActivity.getIntent(context, options);
    }
}
