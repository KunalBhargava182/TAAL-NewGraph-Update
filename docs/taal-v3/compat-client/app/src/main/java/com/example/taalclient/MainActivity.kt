package com.example.taalclient

import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.musediagnostics.taal.InvalidFileNameException
import com.musediagnostics.taal.PreFilter
import com.musediagnostics.taal.TaalDisconnectedException
import com.musediagnostics.taal.TaalNotAvailableForUseException
import com.musediagnostics.taal.TaalPlayer
import com.musediagnostics.taal.TaalRecorder
import com.musediagnostics.taal.core.RecorderState
import com.musediagnostics.taal.dsp.AudioFilterEngine
import com.musediagnostics.taal.uikit.TaalPlayerActivity
import com.musediagnostics.taal.uikit.TaalRecorderActivity
import com.musediagnostics.taal.uikit.util.WavCropper
import com.musediagnostics.taal.utils.SurrUtils
import com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver

/** Every call below is copied from the March 21, 2026 integration guide. */
class MainActivity : AppCompatActivity() {

    private var lastSaved: String? = null

    private val recorderLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val filePath = result.data?.getStringExtra(TaalRecorderActivity.RESULT_FILE_PATH)
            lastSaved = filePath
            Log.i("TAAL_COMPAT", "RESULT_OK filePath=$filePath")
        } else {
            Log.i("TAAL_COMPAT", "RESULT_CANCELED")
        }
    }

    private val receiver = TaalConnectionBroadcastReceiver(
        object : TaalConnectionBroadcastReceiver.TaalConnectionListener {
            override fun onTaalConnect() { Log.i("TAAL_COMPAT", "connect") }
            override fun onTaalDisconnect() { Log.i("TAAL_COMPAT", "disconnect") }
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Button(this).apply {
            text = "Open TAAL Recorder"
            setOnClickListener {
                recorderLauncher.launch(
                    TaalRecorderActivity.getIntent(
                        context = this@MainActivity,
                        preFilter = "HEART",
                        preAmplification = 5,
                        recordingTimeSeconds = 300
                    )
                )
            }
        })
        root.addView(Button(this).apply {
            text = "Open last recording in TAAL Player"
            setOnClickListener {
                lastSaved?.let { startActivity(TaalPlayerActivity.getIntent(context = this@MainActivity, filePath = it)) }
            }
        })
        // v3 build only (the class exists only with -Psdk=v3): recorder with Heart + Lungs only.
        runCatching { Class.forName("com.example.taalclient.V3Examples") }.getOrNull()?.let { cls ->
            root.addView(Button(this).apply {
                text = "v3: Recorder with options (Heart + Lungs)"
                setOnClickListener {
                    val inst = cls.getField("INSTANCE").get(null)
                    val intent = cls.getMethod("recorderWithOptions", android.content.Context::class.java)
                        .invoke(inst, this@MainActivity) as android.content.Intent
                    recorderLauncher.launch(intent)
                }
            })
        }
        root.addView(Button(this).apply {
            text = "Run core API checks"
            setOnClickListener { coreChecks() }
        })
        setContentView(root)

        val status = SurrUtils.isTaalDeviceConnected(this)
        Log.i("TAAL_COMPAT", "status=$status")
        // Java client written against March 21 too
        Log.i("TAAL_COMPAT", "java=" + JavaClient.describe(this))
    }

    override fun onStart() { super.onStart(); receiver.register(this) }
    override fun onStop() { super.onStop(); receiver.unregister(this) }

    private fun coreChecks() {
        val raw = "${filesDir}/recording_1_raw.wav"
        val filtered = "${filesDir}/recording_1_filtered.wav"
        val taalRecorder = TaalRecorder(this)
        taalRecorder.setRawAudioFilePath(raw)
        taalRecorder.setFilteredAudioFilePath(filtered)
        taalRecorder.setRecordingTime(300)
        taalRecorder.setPlayback(false)
        taalRecorder.setPreFilter(PreFilter.HEART)
        taalRecorder.setPreAmplification(5)
        taalRecorder.onInfoListener = object : TaalRecorder.OnInfoListener {
            override fun onStateChange(state: RecorderState) {
                when (state) {
                    RecorderState.RECORDING -> Log.i("TAAL_COMPAT", "recording")
                    RecorderState.STOPPED -> Log.i("TAAL_COMPAT", "stopped")
                    else -> {}
                }
            }
            override fun onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray) {}
        }
        taalRecorder.onLiveStreamListener = object : TaalRecorder.OnLiveStreamListener {
            override fun onNewStream(stream: ByteArray) {}
        }
        try {
            taalRecorder.start()
            Log.i("TAAL_COMPAT", "state=${taalRecorder.getState()}")
            taalRecorder.stop()
        } catch (e: TaalDisconnectedException) {
            Log.i("TAAL_COMPAT", "not connected")
        } catch (e: TaalNotAvailableForUseException) {
            Log.i("TAAL_COMPAT", "in use")
        }
        taalRecorder.reset()

        val taalPlayer = TaalPlayer(this)
        try {
            taalPlayer.setDataSource("/not/a/file.mp3")
        } catch (e: InvalidFileNameException) {
            Log.i("TAAL_COMPAT", "InvalidFileNameException ok")
        }
        taalPlayer.setPreAmplification(0f)
        taalPlayer.setLooping(false)
        taalPlayer.setGraphicEQ(AudioFilterEngine.GraphicEQState(band100Hz = 3f))
        taalPlayer.onPlaybackProgress = { _, _ -> }
        taalPlayer.onPlaybackComplete = { }
        taalPlayer.release()

        Log.i("TAAL_COMPAT", "wavDuration=" + WavCropper.getDurationSeconds(raw) +
            " rate=" + (try { SurrUtils.readSampleRate(raw) } catch (_: Exception) { -1 }))
        Log.i("TAAL_COMPAT", "core checks done")
    }
}
