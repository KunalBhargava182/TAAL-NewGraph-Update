package com.musediagnostics.taal.app.ui.pcgscale

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.musediagnostics.taal.PreFilter
import com.musediagnostics.taal.TaalDisconnectedException
import com.musediagnostics.taal.TaalNotAvailableForUseException
import com.musediagnostics.taal.TaalRecorder
import com.musediagnostics.taal.core.RecorderState
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import com.musediagnostics.taal.app.R
import com.musediagnostics.taal.app.databinding.FragmentPcgscaleRecordingBinding
import com.musediagnostics.taal.app.dsp.HeartBpmCalculator
import com.musediagnostics.taal.app.ecg.pcgscale.PcgAmplitudeScale
import com.musediagnostics.taal.app.ecg.pcgscale.PcgLiveDisplayFilter
import com.musediagnostics.taal.app.ecg.pcgscale.PcgScaleWaveformView
import com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Fork of app's [PcgScaleRecordingFragment] (itself a fork of
 * [com.musediagnostics.taal.app.ui.calibrated.CalibratedRecordingFragment]) for stemz-app,
 * ported so the PcgScale time-true-grid/RMS-auto-scale graph is available here too. Same
 * PcgScale differences from Calibrated as app's copy (see that file's class doc) PLUS
 * stemz-app's own recorder customizations, carried over from
 * [com.musediagnostics.taal.app.ui.recording.RecordingFragment]:
 *
 *  - Heart Basic/Hard toggle instead of the 5-preset filter row: Basic = [PreFilter.HEART]
 *    (20-250Hz), Hard = a local "HEART_HARD" name implemented via setCustomBandpass(20,200)
 *    (not a real taal-core preset, same as stemz's production recorder). Custom lives in its
 *    own top-bar icon.
 *  - 15s hard auto-stop, routed through the real stopRecording() (not
 *    TaalRecorder.setRecordingTime, which bypasses filtered-WAV header finalization) — see
 *    RecordingFragment.kt's AUTO_STOP_SECONDS doc for why.
 */
class PcgScaleRecordingFragment : Fragment() {

    private var _binding: FragmentPcgscaleRecordingBinding? = null
    private val binding get() = _binding!!
    private val viewModel: PcgScaleRecordingViewModel by viewModels()

    private var taalRecorder: TaalRecorder? = null
    private var audioTrack: AudioTrack? = null
    private val waveformEntries = ArrayList<Entry>()

    private var connectionReceiver: TaalConnectionBroadcastReceiver? = null

    private var waveformDataSet: LineDataSet? = null
    private var totalSamplesProcessed = 0L  // Sample-accurate X position counter
    private val bpmCalculator = HeartBpmCalculator()
    private val bpmScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var autoStopJob: Job? = null

    // ── Pre-record "listen" preview (2026-12-01) ─────────────────────────────────────────
    // Live stethoscope sound only (no graph/BPM, nothing kept) so the doctor can find a good
    // spot before pressing Record. Entirely separate from taalRecorder/audioTrack above so the
    // recording flow is untouched. Always forced back OFF on: Record, onPause, disconnect,
    // audio-focus loss, the auto-off timer, and view destruction (see stopPreview).
    private var previewActive = false
    private var previewRecorder: TaalRecorder? = null
    private var previewTrack: AudioTrack? = null
    private var previewFile: File? = null
    private var previewAutoOffJob: Job? = null
    private var previewFocusRequest: AudioFocusRequest? = null

    // Bumped on every start AND stop — late callbacks from a previous preview (the capture
    // coroutine's tail runs after stop()) compare against it and are ignored.
    private var previewSession = 0

    // Same idea as startRecordingAfterPermission: the permission result starts the preview
    // only if the tap on the listen button is what asked for it.
    private var startPreviewAfterPermission = false

    // Derived from the PcgTimeScale on layout — never a free constant (§4.1 heritage).
    private var currentWindowSeconds = 4f

    // Fix C heritage — ~one min/max bucket per horizontal pixel for the session's window.
    // Frozen for the whole recording session (the X axis is a monotonic sample counter, so a
    // mid-session bucket change would space old and new points inconsistently). With zoom
    // impossible on these screens the window can't change under it either.
    private var sessionBucketSize = DOWNSAMPLE_BUCKET_FALLBACK

    // The 60%-fill RMS scaler. Reset at every session start; fed in updateWaveform. Rebuilt
    // (var, not val) if the device reports a different real sample rate — see
    // onSampleRateReported.
    private var amplitudeScale = PcgAmplitudeScale(ASSUMED_SAMPLE_RATE)
    private var appliedFullScale = PcgAmplitudeScale.DEFAULT_INITIAL_FULL_SCALE

    // DISPLAY-ONLY conditioning of the live trace (2026-09-03, same as app/): per-buffer
    // USB-glitch removal + gentle causal high-pass + 500 Hz low-pass + 50/100/150 Hz notches,
    // so the graph shows the heart band instead of rumble/hum/dropout spikes. Never touches
    // the recorded files or the audio monitor — only what is drawn and what the 60%-fill
    // scaler measures. Fresh instance per session (filter state must not leak between recordings).
    private var liveDisplayFilter = PcgLiveDisplayFilter(ASSUMED_SAMPLE_RATE)

    // The rate everything time-derived actually uses. Starts at the 44.1k assumption and is
    // corrected from onProgressUpdate's reported sampleRate on the FIRST buffer of a session.
    // Samsung USB-audio stacks commonly run 48000, not 44100 — with a hardcoded 44100 (what
    // Calibrated/production do) every live X position lands ~8.8% late and a "1 second" box
    // spans ~1.09s of real signal, which reads as "the graph scaling doesn't work" on exactly
    // those devices while OnePlus (44.1k) looks perfect. The player was never affected — it
    // parses the real rate from the WAV header.
    private var actualSampleRate = ASSUMED_SAMPLE_RATE

    companion object {
        // Pre-callback assumption only — corrected by onSampleRateReported. Never use this
        // directly for X mapping or RMS windows; use actualSampleRate.
        private const val ASSUMED_SAMPLE_RATE = 44100f

        // Pre-layout fallback only (plot width not yet known) — same value/reasoning as the
        // Calibrated fork's DOWNSAMPLE_BUCKET_FALLBACK.
        private const val DOWNSAMPLE_BUCKET_FALLBACK = 88

        // Only push a new axis bound to the chart when it moved by more than this fraction —
        // the eased value converges asymptotically and sub-0.5% steps are invisible anyway.
        private const val AXIS_UPDATE_EPSILON_FRACTION = 0.005f

        // Same display-only pre-amp compensation as the Calibrated fork — the trace reflects
        // true acoustic level; the slider only changes loudness. See that fork's constant doc.
        private const val COMPENSATE_PREAMP_IN_DISPLAY = true

        // Halved from the Calibrated fork's 2.0 (explicit user request — ledger Fix 4, re-applied).
        private const val TRACE_LINE_WIDTH_DP = 1.0f

        // Recording auto-stops after this many seconds — driven from here (not
        // TaalRecorder.setRecordingTime) so it goes through the exact same stopRecording()
        // path as a manual Stop tap, which is what actually finalizes the filtered WAV's
        // header and navigates to the player. TaalRecorder's own time-limit auto-stop
        // bypasses that entirely — setRecordingTime is kept below only as a generous
        // safety-net ceiling, not the primary mechanism. Matches
        // RecordingFragment.AUTO_STOP_SECONDS.
        private const val AUTO_STOP_SECONDS = 15

        // Hard cap on the pre-record listen preview — guards against it being left on (heat,
        // battery, USB mic held). TaalRecorder's own limit is set slightly above this as a
        // second backstop.
        private const val PREVIEW_MAX_SECONDS = 120

        // Scratch WAV TaalRecorder insists on writing; deleted after every preview and swept
        // on screen open in case the app was killed mid-preview.
        private const val PREVIEW_FILE_PREFIX = "preview_listen_"
    }

    // Set only by checkPermissionAndRecord() — the proactive on-open request below launches
    // the same permissionLauncher but must NOT auto-start a recording on grant.
    private var startRecordingAfterPermission = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (startRecordingAfterPermission) startRecording()
            else if (startPreviewAfterPermission && _binding != null) startPreview()
        } else if (startRecordingAfterPermission || startPreviewAfterPermission) {
            Toast.makeText(requireContext(), "Audio permission required", Toast.LENGTH_SHORT).show()
        }
        startRecordingAfterPermission = false
        startPreviewAfterPermission = false
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPcgscaleRecordingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupWaveformChart()
        setupFilterButtons()
        setupPreAmpSlider()
        setupButtons()
        observeState()
        setupConnectionReceiver()
        updateScaleCaption()
        requestAudioPermissionIfNeeded()
        sweepStalePreviewFiles()
        updateListenButton()

        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (viewModel.uiState.value == PcgScaleRecordingUiState.RECORDING) {
                        Toast.makeText(
                            requireContext(),
                            "Stop the recording before going back",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )
    }

    private fun setupWaveformChart() {
        val waveformView = binding.pcgScaleWaveformView
        val chart = waveformView.chart
        chart.setTouchEnabled(false) // no pan/zoom while recording — same as production

        // Session-start axis: the amplitude scale's neutral initial value; updateWaveform
        // glides it onto the measured 60%-fill scale as RMS windows close.
        appliedFullScale = PcgAmplitudeScale.DEFAULT_INITIAL_FULL_SCALE
        chart.axisLeft.axisMinimum = -appliedFullScale
        chart.axisLeft.axisMaximum = appliedFullScale

        waveformView.onVisibleSecondsChanged = { seconds ->
            currentWindowSeconds = seconds
            // Don't clobber an in-progress recording's dataset on rotation/resize — only
            // reset to the dummy grid-holder dataset when there's no real data yet.
            if (waveformDataSet == null) {
                // Derive the bucket for the (fixed) effective window — same "effective window,
                // not native density" rule the Calibrated screens learned twice (Fix D class).
                // Re-derived once more if the device reports a different real sample rate
                // (onSampleRateReported), which happens before any real entries exist.
                val plotWidthPx = waveformView.chart.width.toFloat()
                val visibleSampleCount = currentWindowSeconds * actualSampleRate
                val derived = PcgScaleWaveformView.deriveBucketSizeForVisibleRange(visibleSampleCount, plotWidthPx)
                if (derived > 0) sessionBucketSize = derived
                resetChartToDummyData()
            } else {
                waveformView.applyRangeLock()
                chart.invalidate()
            }
        }
        // If layout already happened (e.g. returning to this fragment), derive immediately.
        waveformView.recomputeVisibleSeconds()
        if (chart.data == null) resetChartToDummyData()
    }

    private fun resetChartToDummyData() {
        if (_binding == null) return
        val dummyDataSet = LineDataSet(listOf(Entry(0f, 0f), Entry(currentWindowSeconds, 0f)), "").apply {
            color = Color.TRANSPARENT
            setDrawCircles(false)
            setDrawValues(false)
        }
        binding.pcgScaleWaveformView.chart.data = LineData(dummyDataSet)
        binding.pcgScaleWaveformView.syncGridToChart()
        binding.pcgScaleWaveformView.chart.invalidate()
    }

    private fun updateScaleCaption() {
        if (_binding == null) return
        binding.scaleCaption.text = "1 large box = 1 s · 1 small box = 0.2 s"
    }

    private fun setupPreAmpSlider() {
        binding.ampSlider.value = (viewModel.preAmpDb.value ?: 10).toFloat()
        binding.ampLabel.text = "${viewModel.preAmpDb.value ?: 10} dB"

        binding.ampSlider.addOnChangeListener { _, value, _ ->
            val db = value.toInt()
            viewModel.setPreAmp(db)
            binding.ampLabel.text = "$db dB"
            taalRecorder?.setPreAmplification(db)
            // Safe mid-capture (setPreAmplification has no checkNotRecording guard), so the
            // doctor can raise/lower the listen volume live.
            try { previewRecorder?.setPreAmplification(db) } catch (_: Exception) {}
        }
    }

    private fun setupFilterButtons() {
        // Default: Basic heart filter selected, custom panel hidden
        binding.filterHeartBasic.isChecked = true
        viewModel.setFilter("HEART")
        binding.customRangePanel.visibility = View.GONE
        binding.filterCustomTop.isSelected = false

        binding.heartFilterToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val name = if (checkedId == binding.filterHeartBasic.id) "HEART" else "HEART_HARD"
            viewModel.setFilter(name)
            binding.customRangePanel.visibility = View.GONE
            binding.filterCustomTop.isSelected = false
            dismissKeyboard()
        }

        binding.filterCustomTop.setOnClickListener {
            if (binding.filterCustomTop.isSelected) {
                // Already open — close it and fall back to the default Basic heart filter.
                binding.filterCustomTop.isSelected = false
                binding.customRangePanel.visibility = View.GONE
                binding.filterHeartBasic.isChecked = true
            } else {
                binding.filterCustomTop.isSelected = true
                binding.heartFilterToggle.uncheck(binding.filterHeartBasic.id)
                binding.heartFilterToggle.uncheck(binding.filterHeartHard.id)
                viewModel.setFilter("CUSTOM")
                binding.customRangePanel.visibility = View.VISIBLE
            }
            dismissKeyboard()
        }

        setupCustomRangePanel()
    }

    private fun dismissKeyboard() {
        val imm = requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(requireView().windowToken, 0)
        requireView().clearFocus()
    }

    private fun setupCustomRangePanel() {
        val initLow = viewModel.customLowCut ?: 20f
        val initHigh = viewModel.customHighCut ?: 10000f

        viewModel.customLowCut = initLow
        viewModel.customHighCut = initHigh

        binding.customRangeSlider.values = listOf(
            initLow.coerceIn(0f, 24000f),
            initHigh.coerceIn(0f, 24000f)
        )
        binding.customLowCutInput.setText(initLow.toInt().toString())
        binding.customHighCutInput.setText(initHigh.toInt().toString())

        var isUpdating = false

        binding.customRangeSlider.addOnChangeListener { _, _, _ ->
            if (isUpdating) return@addOnChangeListener
            isUpdating = true
            val vals = binding.customRangeSlider.values
            val low = vals[0].toInt()
            val high = vals[1].toInt()
            binding.customLowCutInput.setText(low.toString())
            binding.customHighCutInput.setText(high.toString())
            viewModel.customLowCut = vals[0]
            viewModel.customHighCut = vals[1]
            isUpdating = false
        }

        binding.customLowCutInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isUpdating) return
                val v = s?.toString()?.toFloatOrNull() ?: return
                viewModel.customLowCut = v.coerceIn(1f, 24000f)
                val currentHigh = binding.customRangeSlider.values[1]
                if (v in 1f..24000f && v < currentHigh) {
                    isUpdating = true
                    binding.customRangeSlider.values = listOf(v, currentHigh)
                    isUpdating = false
                }
            }
        })

        binding.customHighCutInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isUpdating) return
                val v = s?.toString()?.toFloatOrNull() ?: return
                viewModel.customHighCut = v.coerceIn(1f, 24000f)
                val currentLow = binding.customRangeSlider.values[0]
                if (v in 1f..24000f && v > currentLow) {
                    isUpdating = true
                    binding.customRangeSlider.values = listOf(currentLow, v)
                    isUpdating = false
                }
            }
        })
    }

    private fun setupConnectionReceiver() {
        connectionReceiver = TaalConnectionBroadcastReceiver(object :
            TaalConnectionBroadcastReceiver.TaalConnectionListener {
            override fun onTaalConnect() {
                activity?.runOnUiThread {
                    binding.deviceIcon.setColorFilter(Color.parseColor("#128CB2"))
                }
            }

            override fun onTaalDisconnect() {
                activity?.runOnUiThread {
                    binding.deviceIcon.setColorFilter(Color.parseColor("#333333"))
                }
            }
        })
        connectionReceiver?.register(requireContext())
    }

    private fun checkDeviceConnectionStatus() {
        try {
            val usbManager =
                requireContext().getSystemService(android.content.Context.USB_SERVICE) as android.hardware.usb.UsbManager
            if (usbManager.deviceList.isNotEmpty()) {
                binding.deviceIcon.setColorFilter(Color.parseColor("#128CB2"))
            } else {
                binding.deviceIcon.setColorFilter(Color.parseColor("#333333"))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupButtons() {
        binding.infoButton.setOnClickListener {
            val filterName = viewModel.currentFilter.value ?: "HEART"
            // Basic and Hard are both heart placements — same physical stethoscope
            // position, just a different DSP cutoff — so they share the same images.
            val placementFilter = if (filterName == "HEART_HARD") "HEART" else filterName
            com.musediagnostics.taal.app.ui.recording.FilterPlacementDialog.newInstance(placementFilter)
                .show(parentFragmentManager, "filter_placement")
        }

        binding.listenButton.setOnClickListener {
            if (previewActive) stopPreview() else startPreview()
            // MaterialButton auto-toggles "checked" on tap; re-sync to the real state so a
            // refused/failed start (no USB, no permission, error) never looks ON.
            updateListenButton()
        }

        binding.recordButton.setOnClickListener {
            when (viewModel.uiState.value) {
                PcgScaleRecordingUiState.IDLE -> {
                    if (previewActive) {
                        // Release the USB mic fully BEFORE the real recorder opens it (only one
                        // AudioRecord may hold it), then start on the next tick. Back to OFF.
                        stopPreview()
                        binding.recordButton.postDelayed({
                            if (_binding != null && isAdded && taalRecorder == null &&
                                viewModel.uiState.value == PcgScaleRecordingUiState.IDLE
                            ) checkPermissionAndRecord()
                        }, 250)
                    } else {
                        checkPermissionAndRecord()
                    }
                }
                PcgScaleRecordingUiState.RECORDING -> stopRecording()
                else -> resetToIdle()
            }
        }

        // Dead in production too (STOPPED-state UI is never entered — stopRecording()
        // navigates directly to the player) — kept only so the layout/ID surface stays a
        // faithful replica of the Calibrated fork it came from.
        binding.playPauseButton.setOnClickListener {
            val filteredPath = viewModel.currentFilteredPath
            val rawPath = viewModel.currentRecordingPath
            val filterName = viewModel.currentFilter.value ?: "HEART"
            if (filteredPath.isNotEmpty()) {
                val bundle = Bundle().apply {
                    putString("filePath", filteredPath)
                    putString("rawFilePath", rawPath)
                    putString("filterName", filterName)
                    putInt("preAmpDb", viewModel.preAmpDb.value ?: 10)
                }
                findNavController().navigate(R.id.action_pcgScaleRecording_to_pcgScalePlayer, bundle)
            }
        }

        binding.folderButton.setOnClickListener {
            findNavController().navigate(R.id.action_pcgScaleRecording_to_savedRecordings)
        }
    }

    private fun resetToIdle() {
        viewModel.setUiState(PcgScaleRecordingUiState.IDLE)
        viewModel.currentRecordingPath = ""
        viewModel.currentFilteredPath = ""
        waveformEntries.clear()
        waveformDataSet = null
        totalSamplesProcessed = 0L
        amplitudeScale.reset()
        appliedFullScale = PcgAmplitudeScale.DEFAULT_INITIAL_FULL_SCALE
        binding.pcgScaleWaveformView.chart.axisLeft.axisMinimum = -appliedFullScale
        binding.pcgScaleWaveformView.chart.axisLeft.axisMaximum = appliedFullScale

        resetChartToDummyData()
        binding.pcgScaleWaveformView.chart.moveViewToX(0f)
        binding.pcgScaleWaveformView.syncGridToChart()

        binding.bpmText.text = "-- BPM"
        updateScaleCaption()
    }

    /**
     * Enable or disable all filter controls (Basic/Hard toggle + Custom) together.
     * Alpha is dimmed when disabled so the user gets a clear visual cue
     * that filters are locked during recording.
     */
    private fun setFilterButtonsEnabled(enabled: Boolean) {
        val alpha = if (enabled) 1f else 0.4f
        listOf(
            binding.filterHeartBasic,
            binding.filterHeartHard,
            binding.filterCustomTop
        ).forEach {
            it.isEnabled = enabled
            it.alpha = alpha
        }
        if (!enabled) {
            binding.customRangePanel.visibility = View.GONE
        } else if (viewModel.currentFilter.value == "CUSTOM") {
            binding.customRangePanel.visibility = View.VISIBLE
        }
        // Feature A: hum filter state is fixed per session, same as the preset filter
        // buttons. Re-added per request (2026-09-04) — was removed 2026-09-03.
        binding.humFilterSwitch.isEnabled = enabled
        binding.humFilterSwitch.alpha = alpha
    }

    private fun observeState() {
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                PcgScaleRecordingUiState.IDLE -> {
                    binding.actionText.text = getString(R.string.start_recording)
                    binding.recordButton.visibility = View.VISIBLE
                    binding.bottomBar.visibility = View.VISIBLE
                    binding.preRecordingButtons.visibility = View.VISIBLE
                    binding.recordingButtons.visibility = View.GONE
                    binding.recordButton.setImageResource(R.drawable.ic_recording_start1)
                    binding.timerText.text = getString(R.string.timer_default)
                    binding.ampSlider.isEnabled = true
                    binding.ampSliderContainer.alpha = 1f
                    // Filters stay locked while the listen preview is running (fixed per session).
                    setFilterButtonsEnabled(!previewActive)
                    updateListenButton()
                }

                PcgScaleRecordingUiState.RECORDING -> {
                    binding.actionText.text = getString(R.string.stop_recording)
                    binding.recordButton.visibility = View.VISIBLE
                    binding.bottomBar.visibility = View.GONE
                    binding.preRecordingButtons.visibility = View.GONE
                    binding.recordingButtons.visibility = View.GONE
                    binding.recordButton.setImageResource(R.drawable.ic_recording_stop)
                    binding.ampSlider.isEnabled = false
                    binding.ampSliderContainer.alpha = 0.55f
                    setFilterButtonsEnabled(false)
                    updateListenButton()
                }

                else -> {}
            }
        }

        viewModel.timerSeconds.observe(viewLifecycleOwner) { seconds ->
            binding.timerText.text = viewModel.formatTimer(seconds)
            // ~1 Hz while recording — cheap place to refresh the live diagnostics caption.
            if (viewModel.uiState.value == PcgScaleRecordingUiState.RECORDING) updateScaleCaption()
        }

        viewModel.bpm.observe(viewLifecycleOwner) { bpm ->
            binding.bpmText.text = if (bpm > 0) getString(R.string.bpm_format, bpm) else "-- BPM"
        }
    }

    private fun checkPermissionAndRecord() {
        if (ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            startRecordingAfterPermission = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    /** Asks for RECORD_AUDIO as soon as this (startDestination) screen opens, rather than
     *  waiting for the user to tap Start Recording. Does not auto-start a recording on grant —
     *  see startRecordingAfterPermission. A no-op once already granted, and Android itself
     *  won't re-show the system dialog if the user already denied it before. */
    private fun requestAudioPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startRecording(isRetry: Boolean = false) {
        dismissKeyboard()

        val filterName = viewModel.currentFilter.value ?: "HEART"

        if (filterName == "CUSTOM") {
            val low = viewModel.customLowCut
            val high = viewModel.customHighCut
            val lowText = binding.customLowCutInput.text?.toString()?.trim()
            val highText = binding.customHighCutInput.text?.toString()?.trim()

            val message = when {
                lowText.isNullOrEmpty() && highText.isNullOrEmpty() ->
                    "Low Cut and High Cut cannot be blank.\nPlease enter valid frequency values (e.g. Low Cut: 20 Hz, High Cut: 1000 Hz)."
                lowText.isNullOrEmpty() ->
                    "Low Cut cannot be blank.\nPlease enter a frequency greater than 0 Hz."
                highText.isNullOrEmpty() ->
                    "High Cut cannot be blank.\nPlease enter a frequency greater than 0 Hz."
                low == null || low <= 0f ->
                    "Low Cut cannot be 0 Hz.\nA value of 0 Hz disables the filter entirely. Please enter a frequency greater than 0 Hz (e.g. 20 Hz)."
                high == null || high <= 0f ->
                    "High Cut cannot be 0 Hz.\nA value of 0 Hz disables the filter entirely. Please enter a frequency greater than 0 Hz (e.g. 1000 Hz)."
                low >= high ->
                    "Low Cut (${low.toInt()} Hz) must be less than High Cut (${high.toInt()} Hz).\nPlease adjust the values so the passband is valid."
                else -> null
            }

            if (message != null) {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Custom Filter")
                    .setMessage(message)
                    .setPositiveButton("OK") { d, _ -> d.dismiss() }
                    .show()
                return
            }
        }

        try {
            val ts = System.currentTimeMillis()
            val rawFilePath = "${requireContext().filesDir}/pcg_recording_${ts}_raw.wav"
            val filteredFilePath = "${requireContext().filesDir}/pcg_recording_${ts}_filtered.wav"
            viewModel.currentRecordingPath = rawFilePath
            viewModel.currentFilteredPath = filteredFilePath

            taalRecorder = TaalRecorder(requireContext()).apply {
                setRawAudioFilePath(rawFilePath)
                setFilteredAudioFilePath(filteredFilePath)
                // Generous safety-net ceiling only — the real 15s auto-stop is driven by
                // autoStopJob below, since that goes through stopRecording() and correctly
                // finalizes the filtered file (see AUTO_STOP_SECONDS' comment).
                setRecordingTime(30)
                setPlayback(false)
                setPreAmplification(viewModel.preAmpDb.value ?: 10)
                // Feature A: opt-in hum/rumble filter, default off. Not yet persisted across
                // sessions — read fresh from the switch every recording. Re-added per request
                // (2026-09-04) — was removed 2026-09-03.
                setHumRumbleFilterEnabled(binding.humFilterSwitch.isChecked)
                when (filterName) {
                    "CUSTOM" -> setCustomBandpass(
                        viewModel.customLowCut!!.toDouble(),
                        viewModel.customHighCut!!.toDouble()
                    )
                    // Not a taal-core preset — implemented locally via the same
                    // custom-bandpass path the SDK already exposes.
                    "HEART_HARD" -> setCustomBandpass(20.0, 200.0)
                    else -> setPreFilter(PreFilter.valueOf(filterName))
                }

                onInfoListener = object : TaalRecorder.OnInfoListener {
                    override fun onStateChange(state: RecorderState) {
                        activity?.runOnUiThread {
                            when (state) {
                                RecorderState.RECORDING -> viewModel.setUiState(PcgScaleRecordingUiState.RECORDING)
                                RecorderState.STOPPED -> viewModel.setUiState(PcgScaleRecordingUiState.STOPPED)
                                else -> {}
                            }
                        }
                    }

                    override fun onRawProgressUpdate(data: FloatArray) {}

                    override fun onDeviceDisconnected() {
                        activity?.runOnUiThread {
                            if (isAdded && _binding != null) {
                                autoStopJob?.cancel()
                                autoStopJob = null
                                stopAudioMonitor()
                                taalRecorder = null

                                if (viewModel.currentRecordingPath.isNotEmpty()) {
                                    try { File(viewModel.currentRecordingPath).delete() } catch (_: Exception) {}
                                }
                                if (viewModel.currentFilteredPath.isNotEmpty()) {
                                    try { File(viewModel.currentFilteredPath).delete() } catch (_: Exception) {}
                                }

                                Toast.makeText(
                                    requireContext(),
                                    "Device disconnected. Please connect the device.",
                                    Toast.LENGTH_LONG
                                ).show()
                                resetToIdle()
                            }
                        }
                    }

                    // "Ready to Capture" cold-start warning intentionally not shown here —
                    // onSilentRecordingDetected defaults to a no-op in TaalRecorder.OnInfoListener
                    // (same call this app's production RecordingFragment made — see that
                    // file's comment for the false-positive history on this hardware).

                    override fun onProgressUpdate(
                        sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray
                    ) {
                        audioTrack?.let { track ->
                            val pcm = ShortArray(data.size) { i ->
                                (data[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            track.write(pcm, 0, pcm.size)
                        }

                        val shouldCompute = bpmCalculator.addSamples(data)
                        if (shouldCompute) {
                            bpmScope.launch {
                                val bpm = bpmCalculator.computeBpm()
                                if (bpm > 0) {
                                    withContext(Dispatchers.Main) {
                                        if (isAdded && _binding != null) {
                                            viewModel.setBpm(bpm)
                                        }
                                    }
                                }
                            }
                        }

                        // Undo pre-amp gain before drawing AND before RMS measurement — the
                        // 60%-fill scale must be computed from the same true-acoustic-level
                        // data the trace draws, or the fill fraction would depend on the
                        // slider position. Same tradeoff note as the Calibrated fork's
                        // COMPENSATE_PREAMP_IN_DISPLAY doc.
                        val preAmpDb = viewModel.preAmpDb.value ?: 10
                        val preAmpGain = Math.pow(10.0, preAmpDb / 20.0).toFloat()
                        val displayData = if (COMPENSATE_PREAMP_IN_DISPLAY && preAmpGain > 1.001f) {
                            FloatArray(data.size) { i -> data[i] / preAmpGain }
                        } else {
                            data
                        }

                        activity?.runOnUiThread {
                            if (isAdded && _binding != null) {
                                onSampleRateReported(sampleRate)
                                updateWaveform(displayData)
                                val elapsed = timeStamp.toInt()
                                viewModel.updateTimer(elapsed)
                            }
                        }
                    }
                }
            }

            waveformEntries.clear()
            waveformDataSet = null
            totalSamplesProcessed = 0L
            bpmCalculator.reset()
            amplitudeScale.reset()
            liveDisplayFilter = PcgLiveDisplayFilter(actualSampleRate)
            appliedFullScale = PcgAmplitudeScale.DEFAULT_INITIAL_FULL_SCALE
            binding.pcgScaleWaveformView.chart.axisLeft.axisMinimum = -appliedFullScale
            binding.pcgScaleWaveformView.chart.axisLeft.axisMaximum = appliedFullScale

            resetChartToDummyData()
            binding.pcgScaleWaveformView.chart.moveViewToX(0f)
            binding.pcgScaleWaveformView.syncGridToChart()
            startAudioMonitor()
            taalRecorder?.start()

            autoStopJob?.cancel()
            autoStopJob = bpmScope.launch {
                delay(AUTO_STOP_SECONDS * 1000L)
                withContext(Dispatchers.Main) {
                    if (isAdded && _binding != null && viewModel.uiState.value == PcgScaleRecordingUiState.RECORDING) {
                        stopRecording()
                    }
                }
            }

        } catch (e: Exception) {
            // The USB mic can still be mid-release right after the listen preview was switched
            // off — retry ONCE shortly after before surfacing an error.
            if (e is TaalNotAvailableForUseException && !isRetry) {
                stopAudioMonitor()
                taalRecorder = null
                binding.recordButton.postDelayed({
                    if (_binding != null && isAdded && taalRecorder == null &&
                        viewModel.uiState.value == PcgScaleRecordingUiState.IDLE
                    ) startRecording(isRetry = true)
                }, 400)
                return
            }
            stopAudioMonitor()
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Recording Error").setMessage(e.message)
                .setPositiveButton("OKAY") { dialog, _ -> dialog.dismiss() }.show()
            viewModel.setUiState(PcgScaleRecordingUiState.IDLE)
        }
    }

    // ───────────────────────── Pre-record "listen" preview ─────────────────────────────────

    private fun updateListenButton() {
        val b = _binding ?: return
        val idle = viewModel.uiState.value == PcgScaleRecordingUiState.IDLE
        // ON = filled #128CB2 + white icon, OFF = outlined + #128CB2 icon (same selectors as
        // the Basic/Hard filter buttons, driven by the checked state).
        b.listenButton.isChecked = previewActive
        b.listenButton.icon = ContextCompat.getDrawable(
            requireContext(),
            if (previewActive) R.drawable.ic_volume_up else R.drawable.ic_speaker_muted
        )
        b.listenButton.isEnabled = idle
        b.listenButton.alpha = if (idle) 1f else 0.3f
    }

    /** Remove scratch WAVs left behind if the app was killed mid-preview. */
    private fun sweepStalePreviewFiles() {
        try {
            requireContext().cacheDir.listFiles { f -> f.name.startsWith(PREVIEW_FILE_PREFIX) }
                ?.forEach { try { it.delete() } catch (_: Exception) {} }
        } catch (_: Exception) {}
    }

    private fun startPreview() {
        if (_binding == null || !isAdded || previewActive) return
        // Never while a recording exists/is starting — the mic is single-owner.
        if (taalRecorder != null || viewModel.uiState.value != PcgScaleRecordingUiState.IDLE) return

        if (ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            startPreviewAfterPermission = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        val usbOk = try {
            val usb = requireContext().getSystemService(android.content.Context.USB_SERVICE)
                as android.hardware.usb.UsbManager
            usb.deviceList.isNotEmpty()
        } catch (_: Exception) { false }
        if (!usbOk) {
            Toast.makeText(requireContext(), "Connect the stethoscope to listen", Toast.LENGTH_SHORT).show()
            return
        }

        val filterName = viewModel.currentFilter.value ?: "HEART"
        if (filterName == "CUSTOM") {
            val low = viewModel.customLowCut
            val high = viewModel.customHighCut
            // Blank boxes never reach viewModel (the TextWatchers ignore unparsable text), so
            // check the fields too — same rule startRecording() enforces.
            val blank = binding.customLowCutInput.text?.toString()?.trim().isNullOrEmpty() ||
                binding.customHighCutInput.text?.toString()?.trim().isNullOrEmpty()
            if (blank || low == null || high == null || low <= 0f || high <= 0f || low >= high) {
                Toast.makeText(requireContext(), "Fix the Custom filter range first", Toast.LENGTH_SHORT).show()
                return
            }
        }

        dismissKeyboard()
        val session = ++previewSession
        var track: AudioTrack? = null
        var recorder: TaalRecorder? = null
        try {
            val file = File(requireContext().cacheDir, "$PREVIEW_FILE_PREFIX${System.currentTimeMillis()}.wav")
            previewFile = file

            val minBuf = AudioTrack.getMinBufferSize(
                44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) throw IllegalStateException("Audio output unavailable")
            track = AudioTrack(
                AudioManager.STREAM_MUSIC, 44100, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, minBuf * 2, AudioTrack.MODE_STREAM
            )
            if (track.state != AudioTrack.STATE_INITIALIZED) throw IllegalStateException("Audio output unavailable")

            recorder = TaalRecorder(requireContext()).apply {
                setRawAudioFilePath(file.absolutePath)
                // No filtered file: nothing to keep. Core's own limit sits just above ours.
                setRecordingTime(PREVIEW_MAX_SECONDS + 5)
                setPlayback(false)
                setPreAmplification(viewModel.preAmpDb.value ?: 10)
                setHumRumbleFilterEnabled(binding.humFilterSwitch.isChecked)
                when (filterName) {
                    "CUSTOM" -> setCustomBandpass(
                        viewModel.customLowCut!!.toDouble(), viewModel.customHighCut!!.toDouble()
                    )
                    "HEART_HARD" -> setCustomBandpass(20.0, 200.0)
                    else -> setPreFilter(PreFilter.valueOf(filterName))
                }

                val outTrack = track
                onInfoListener = object : TaalRecorder.OnInfoListener {
                    // Deliberately NOT mapped to viewModel.uiState — preview is not a recording.
                    override fun onStateChange(state: RecorderState) {
                        if (state == RecorderState.STOPPED) {
                            activity?.runOnUiThread {
                                if (_binding != null && previewActive && session == previewSession) stopPreview()
                            }
                        }
                    }

                    override fun onRawProgressUpdate(data: FloatArray) {}

                    override fun onDeviceDisconnected() {
                        activity?.runOnUiThread {
                            if (_binding != null && previewActive && session == previewSession) {
                                stopPreview()
                                Toast.makeText(
                                    requireContext(),
                                    "Device disconnected. Please connect the device.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }

                    override fun onProgressUpdate(
                        sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray
                    ) {
                        if (session != previewSession) return
                        try {
                            val pcm = ShortArray(data.size) { i ->
                                (data[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            // Blocking write on purpose (see audiotrack non-blocking gotcha).
                            outTrack?.write(pcm, 0, pcm.size)
                        } catch (_: Exception) {
                            // Track released underneath us during a stop — harmless.
                        }
                    }
                }
            }

            requestPreviewAudioFocus()
            track.play()
            previewTrack = track
            previewRecorder = recorder
            previewActive = true
            recorder.start()

            binding.root.keepScreenOn = true
            setFilterButtonsEnabled(false)
            updateListenButton()
            Toast.makeText(
                requireContext(), "Listening… Put on headphones to avoid echo. Auto-off after 2 min.",
                Toast.LENGTH_SHORT
            ).show()

            previewAutoOffJob?.cancel()
            previewAutoOffJob = bpmScope.launch {
                delay(PREVIEW_MAX_SECONDS * 1000L)
                withContext(Dispatchers.Main) {
                    if (_binding != null && previewActive && session == previewSession) {
                        stopPreview()
                        Toast.makeText(requireContext(), "Listening stopped (2 min limit)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (e: Exception) {
            // Roll everything back to OFF; Record must keep working regardless.
            if (previewRecorder == null) {
                try { recorder?.stop() } catch (_: Exception) {}
                try { track?.release() } catch (_: Exception) {}
            }
            stopPreview()
            val msg = when (e) {
                is TaalDisconnectedException -> "Connect the stethoscope to listen"
                is TaalNotAvailableForUseException -> "Stethoscope is in use by another app"
                else -> "Couldn't start listening"
            }
            if (_binding != null) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Idempotent and exception-safe — every path that must force the preview OFF funnels here.
     * Releases the USB mic first (recorder), then the speaker track, focus, timer, wake flag
     * and scratch file.
     */
    private fun stopPreview() {
        val wasActive = previewActive
        previewActive = false
        previewSession++
        previewAutoOffJob?.cancel()
        previewAutoOffJob = null

        val rec = previewRecorder
        previewRecorder = null
        try { rec?.stop() } catch (_: Exception) {}

        val track = previewTrack
        previewTrack = null
        try { track?.stop() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}

        abandonPreviewAudioFocus()

        // The capture coroutine's tail may still be finalizing the scratch WAV for a moment —
        // delete a beat later; sweepStalePreviewFiles() catches anything missed.
        val file = previewFile
        previewFile = null
        if (file != null) {
            bpmScope.launch {
                delay(1500)
                try { file.delete() } catch (_: Exception) {}
            }
        }

        val b = _binding
        if (b != null) {
            b.root.keepScreenOn = false
            if (wasActive && viewModel.uiState.value == PcgScaleRecordingUiState.IDLE) {
                setFilterButtonsEnabled(true)
            }
            updateListenButton()
        }
    }

    private fun requestPreviewAudioFocus() {
        try {
            val am = requireContext().getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener { change ->
                    // A call/other app took the speaker — switch the preview OFF.
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    ) {
                        activity?.runOnUiThread { if (_binding != null && previewActive) stopPreview() }
                    }
                }
                .build()
            previewFocusRequest = req
            am.requestAudioFocus(req)
        } catch (_: Exception) {
            // Focus is a nicety; preview still works without it.
        }
    }

    private fun abandonPreviewAudioFocus() {
        try {
            val req = previewFocusRequest ?: return
            previewFocusRequest = null
            (requireContext().getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager)
                .abandonAudioFocusRequest(req)
        } catch (_: Exception) {}
    }

    private fun startAudioMonitor() {
        val minBuf = AudioTrack.getMinBufferSize(
            44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        audioTrack = AudioTrack(
            AudioManager.STREAM_MUSIC,
            44100,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2,
            AudioTrack.MODE_STREAM
        ).apply { play() }
    }

    private fun stopAudioMonitor() {
        try { audioTrack?.stop() } catch (_: Exception) {}
        try { audioTrack?.release() } catch (_: Exception) {}
        audioTrack = null
    }

    private fun stopRecording() {
        autoStopJob?.cancel()
        autoStopJob = null
        stopAudioMonitor()
        try { taalRecorder?.stop() } catch (_: Exception) {}
        taalRecorder = null

        val filteredPath = viewModel.currentFilteredPath
        val rawPath = viewModel.currentRecordingPath
        val filterName = viewModel.currentFilter.value ?: "HEART"

        if (filteredPath.isNotEmpty()) {
            val bundle = Bundle().apply {
                putString("filePath", filteredPath)
                putString("rawFilePath", rawPath)
                putBoolean("isNewRecording", true)
                putString("filterName", filterName)
                // So the Player can undo this recording's actual pre-amp gain and both draw
                // and RMS-measure the same true-acoustic-level trace the recorder showed live.
                putInt("preAmpDb", viewModel.preAmpDb.value ?: 10)
            }
            findNavController().navigate(R.id.action_pcgScaleRecording_to_pcgScalePlayer, bundle)
        }
    }

    /**
     * Adopt the sample rate the recorder actually reports (first buffer of a session) in
     * place of the 44.1k assumption. Everything derived from the rate is rebuilt: the RMS
     * scaler's hop/window sizes and the min/max bucket density. Runs on the UI thread before
     * updateWaveform ever plots a real entry, so no already-plotted X positions need fixing;
     * a rate change mid-session (never observed — USB audio rate is fixed per stream) would
     * only mis-place the handful of entries already drawn, not corrupt state.
     */
    private fun onSampleRateReported(reportedRate: Int) {
        if (reportedRate <= 0) return
        val rate = reportedRate.toFloat()
        if (rate == actualSampleRate) return
        actualSampleRate = rate
        amplitudeScale = PcgAmplitudeScale(rate)
        liveDisplayFilter = PcgLiveDisplayFilter(rate)
        val plotWidthPx = binding.pcgScaleWaveformView.chart.width.toFloat()
        val derived = PcgScaleWaveformView.deriveBucketSizeForVisibleRange(
            currentWindowSeconds * rate, plotWidthPx
        )
        if (derived > 0) sessionBucketSize = derived
    }

    /**
     * PcgScale counterpart of the Calibrated fork's updateWaveform(). Differences:
     *  - X window comes from the PcgTimeScale (fixed 1s/0.2s squares), and the grid is
     *    re-synced to the chart's left edge after every page snap so the second labels stay
     *    pinned to real recording time.
     *  - Y-axis is fed live: this buffer goes into [amplitudeScale], and the eased 60%-fill
     *    full-scale is applied whenever it has moved by more than a fraction of a percent.
     */
    private fun updateWaveform(rawDisplayData: FloatArray) {
        if (_binding == null || !isAdded) return
        val waveformView = binding.pcgScaleWaveformView
        val chart = waveformView.chart

        // Display-only conditioning (see liveDisplayFilter): the scaler and the trace both
        // see the cleaned signal, so the fill target is measured on what is actually drawn.
        val data = liveDisplayFilter.process(rawDisplayData)

        // Feed the RMS scaler and glide the axis toward the measured 60%-fill scale.
        amplitudeScale.addSamples(data)
        val fullScale = amplitudeScale.smoothedFullScale()
        if (abs(fullScale - appliedFullScale) > appliedFullScale * AXIS_UPDATE_EPSILON_FRACTION) {
            appliedFullScale = fullScale
            chart.axisLeft.axisMinimum = -fullScale
            chart.axisLeft.axisMaximum = fullScale
        }

        val bufferStartSample = totalSamplesProcessed
        val newEntries = PcgScaleWaveformView.downsampleMinMax(data, sessionBucketSize) { j ->
            (bufferStartSample + j).toFloat() / actualSampleRate
        }
        waveformEntries.addAll(newEntries)
        totalSamplesProcessed += data.size

        val latestX = totalSamplesProcessed.toFloat() / actualSampleRate
        val windowSeconds = currentWindowSeconds

        val currentPage = (latestX / windowSeconds).toInt()
        val currentViewX = currentPage * windowSeconds

        val minXToKeep = PcgScaleWaveformView.ringTrimMinX(latestX, windowSeconds)
        if (minXToKeep > 0) {
            val iterator = waveformEntries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().x < minXToKeep) iterator.remove() else break
            }
        }

        val snapshot = ArrayList(waveformEntries)
        val ds = waveformDataSet

        if (ds == null || chart.data == null) {
            waveformDataSet = LineDataSet(snapshot, "Waveform").apply {
                color = ContextCompat.getColor(requireContext(), R.color.waveform_blue)
                setDrawCircles(false)
                setDrawValues(false)
                lineWidth = TRACE_LINE_WIDTH_DP
                mode = LineDataSet.Mode.LINEAR
                setDrawHighlightIndicators(false)
            }
            chart.data = LineData(waveformDataSet)
        } else {
            ds.values = snapshot
            chart.data?.notifyDataChanged()
        }

        chart.notifyDataSetChanged()

        waveformView.applyRangeLock()
        chart.moveViewToX(currentViewX)
        // Programmatic camera move — the gesture listener can't see it, sync by hand so the
        // grid's second labels track the page snap.
        waveformView.syncGridToChart()
        chart.invalidate()
    }

    override fun onPause() {
        // Leaving the screen / app to background / screen off → listen preview always OFF.
        stopPreview()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        updateListenButton()

        checkDeviceConnectionStatus()
        if (taalRecorder == null) {
            resetToIdle()
        }
        viewModel.setPreAmp(10)
        binding.ampSlider.value = 10f
        binding.ampLabel.text = "10 dB"

        binding.pcgScaleWaveformView.recomputeVisibleSeconds()
        binding.pcgScaleWaveformView.chart.invalidate()

        updateScaleCaption()
    }

    override fun onDestroyView() {
        stopPreview()
        super.onDestroyView()
        connectionReceiver?.unregister(requireContext())
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        stopPreview()
        bpmScope.cancel()
        stopAudioMonitor()
        try { taalRecorder?.stop() } catch (_: Exception) {}
    }
}
