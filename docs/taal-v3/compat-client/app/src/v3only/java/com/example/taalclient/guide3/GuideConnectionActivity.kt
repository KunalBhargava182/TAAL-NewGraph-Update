// Code copied from TAAL_SDK_Integration_Guide_v3.0.0 sections 9-15, compiled against the 3.0.0 AARs.
package com.example.taalclient.guide3

import android.content.Context
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.musediagnostics.taal.InvalidFileNameException
import com.musediagnostics.taal.PreFilter
import com.musediagnostics.taal.TaalDisconnectedException
import com.musediagnostics.taal.TaalPlayer
import com.musediagnostics.taal.TaalRecorder
import com.musediagnostics.taal.core.RecorderState
import com.musediagnostics.taal.dsp.AudioFilterEngine
import com.musediagnostics.taal.uikit.TaalPlayerActivity
import com.musediagnostics.taal.uikit.TaalRecorderActivity
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity
import com.musediagnostics.taal.uikit.TaalUiOptions
import com.musediagnostics.taal.utils.SurrUtils
import com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver

class GuideConnectionActivity : AppCompatActivity() {

    private val receiver = TaalConnectionBroadcastReceiver(
        object : TaalConnectionBroadcastReceiver.TaalConnectionListener {
            override fun onTaalConnect() { showStatus() }
            override fun onTaalDisconnect() { showStatus() }
        }
    )

    override fun onStart() {
        super.onStart()
        receiver.register(this)
        showStatus()
    }

    override fun onStop() {
        receiver.unregister(this)
        super.onStop()
    }

    private fun showStatus() {
        val connected = SurrUtils.isTaalDeviceConnected(this) == SurrUtils.ConnectionStatus.CONNECTED
    }

    private val recorderLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val filePath = result.data?.getStringExtra(TaalRecorderActivity.RESULT_FILE_PATH)
        }
    }

    fun launches(filePath: String) {
        recorderLauncher.launch(
            TaalRecorderActivity.getIntent(
                context = this,
                preFilter = "HEART",
                preAmplification = 5,
                recordingTimeSeconds = 300
            )
        )
        recorderLauncher.launch(
            TaalRecorderActivity.getIntent(
                this,
                TaalUiOptions(
                    preFilter = "LUNGS",
                    recordingTimeSeconds = 60,
                    listenButton = false,
                    filters = listOf("HEART", "LUNGS")
                )
            )
        )
        startActivity(TaalPlayerActivity.getIntent(context = this, filePath = "/path/to/recording_filtered.wav"))
        startActivity(TaalPlayerActivity.getIntent(this, filePath, TaalUiOptions(heartSoundAnalysis = false)))
        startActivity(TaalSavedRecordingsActivity.getIntent(this))
        startActivity(TaalSavedRecordingsActivity.getIntent(this, TaalUiOptions(shareWithGraph = false)))
    }

    fun core(context: Context, filePath: String) {
        val status: SurrUtils.ConnectionStatus = SurrUtils.isTaalDeviceConnected(context)
        if (status == SurrUtils.ConnectionStatus.CONNECTED) { }

        val taalRecorder = TaalRecorder(context)
        taalRecorder.setRawAudioFilePath("${context.filesDir}/recording_1_raw.wav")
        taalRecorder.setFilteredAudioFilePath("${context.filesDir}/recording_1_filtered.wav")
        taalRecorder.setRecordingTime(300)
        taalRecorder.setPreFilter(PreFilter.HEART)
        taalRecorder.setPreAmplification(5)
        taalRecorder.setCustomBandpass(20.0, 1000.0)
        taalRecorder.onInfoListener = object : TaalRecorder.OnInfoListener {
            override fun onStateChange(state: RecorderState) {
                when (state) {
                    RecorderState.RECORDING -> { }
                    RecorderState.STOPPED -> { }
                    else -> {}
                }
            }
            override fun onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray) { }
            override fun onRawProgressUpdate(data: FloatArray) { }
            override fun onDeviceDisconnected() { }
            override fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) { }
        }
        taalRecorder.onLiveStreamListener = object : TaalRecorder.OnLiveStreamListener {
            override fun onNewStream(stream: ByteArray) { }
        }
        try { taalRecorder.start() } catch (e: TaalDisconnectedException) { }
        taalRecorder.stop()
        taalRecorder.reset()
        val s: RecorderState = taalRecorder.getState()

        val taalPlayer = TaalPlayer(context)
        try { taalPlayer.setDataSource(filePath) } catch (e: InvalidFileNameException) { }
        if (!filePath.contains("_filtered")) taalPlayer.setPreFilter(PreFilter.HEART)
        taalPlayer.setCustomBandpass(20.0, 600.0)
        taalPlayer.setPreAmplification(0f)
        taalPlayer.setGraphicEQ(AudioFilterEngine.GraphicEQState(0f, 0f, 0f, 0f, 0f))
        taalPlayer.setLooping(false)
        taalPlayer.onPlaybackProgress = { timestamp, data -> }
        taalPlayer.onPlaybackComplete = { }
        taalPlayer.prepare(); taalPlayer.start(); taalPlayer.stop(); taalPlayer.release(); taalPlayer.reset()
    }
}
