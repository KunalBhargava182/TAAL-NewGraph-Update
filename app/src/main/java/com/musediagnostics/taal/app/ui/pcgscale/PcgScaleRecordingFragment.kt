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
import com.musediagnostics.taal.app.ecg.pcgscale.PcgDisplayFilter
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
 * Fork of [com.musediagnostics.taal.app.ui.calibrated.CalibratedRecordingFragment] (not
 * modified) for the PcgScale screens. Same UI, filters, pre-amp, dual-file output, controls
 * and lifecycle shape; the differences, all deliberate and all confined to how the graph is
 * drawn:
 *
 *  - TIME grid, not mm grid: the trace sits on [PcgScaleWaveformView]'s 1-large-box-per-second
 *    grid ([com.musediagnostics.taal.app.ecg.pcgscale.PcgTimeScale]) with second labels along
 *    the bottom. No DpiCalibration, no paper speed, no GraphCalibration override — none of
 *    those concepts exist on this screen family.
 *  - Y-axis is RMS-auto-scaled to ~60% fill via [PcgAmplitudeScale], replacing both the fixed
 *    FIXED_FULL_SCALE scheme (Calibrated) and the old warmup/peak lock (production). The axis
 *    updates as each 5-second RMS window closes, eased so it glides rather than pops — see
 *    PcgAmplitudeScale's class doc for exactly how "60% excluding noise" is computed and why
 *    a single loud transient can no longer peg the scale.
 *
 * The amplitude scale is pure state fed from the audio callback's existing UI hop — it holds
 * no thread, handler, or session, so there is nothing extra to release in onPause/onDestroy;
 * the recorder teardown contract is byte-for-byte the Calibrated one.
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

    // ── Pre-record "listen" preview (TAAL v3, ported from stemz-app) ──────────────────────
    // Live stethoscope sound only (no graph/BPM, nothing kept) so the doctor can find a good
    // spot before pressing Record. Entirely separate from taalRecorder/audioTrack so the
    // recording flow is untouched. Always forced back OFF on: Record, onPause, disconnect,
    // audio-focus loss, the auto-off timer, and view destruction (see stopPreview).
    private var previewActive = false
    private var previewRecorder: TaalRecorder? = null
    private var previewTrack: AudioTrack? = null
    private var previewFile: File? = null
    private var previewAutoOffJob: Job? = null
    private var previewFocusRequest: AudioFocusRequest? = null

    // Bumped on every start AND stop: late callbacks from a previous preview are ignored.
    private var previewSession = 0

    // The permission result starts the preview only if the listen tap is what asked for it.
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

    // The rate everything time-derived actually uses. Starts at the 44.1k assumption and is
    // corrected from onProgressUpdate's reported sampleRate on the FIRST buffer of a session.
    // Samsung USB-audio stacks commonly run 48000, not 44100 — with a hardcoded 44100 (what
    // Calibrated/production do) every live X position lands ~8.8% late and a "1 second" box
    // spans ~1.09s of real signal, which reads as "the graph scaling doesn't work" on exactly
    // those devices while OnePlus (44.1k) looks perfect. The player was never affected — it
    // parses the real rate from the WAV header.
    private var actualSampleRate = ASSUMED_SAMPLE_RATE

    // TAAL v3 (2026-12-22, ported from stemz-app): DISPLAY-ONLY live Clean Graph. Per-buffer
    // click removal + causal band-pass (+ hum notches for heart-family filters), settings per
    // filter from PcgDisplayFilter.Params.liveForFilter. Never touches the recorded files or
    // what you hear: only the drawn trace and what the 60%-fill scaler measures. A fresh
    // instance per session so filter state never leaks between recordings.
    private var liveDisplayFilter = PcgLiveDisplayFilter(ASSUMED_SAMPLE_RATE)

    private fun newLiveDisplayFilter(rate: Float) = PcgLiveDisplayFilter(
        rate, PcgDisplayFilter.Params.liveForFilter(viewModel.currentFilter.value)
    )

    companion object {
        // Pre-callback assumption only — corrected by onSampleRateReported. Never use this
        // directly for X mapping or RMS windows; use actualSampleRate.
        private const val ASSUMED_SAMPLE_RATE = 44100f

        // Hard cap on the pre-record listen preview (heat, battery, USB mic held).
        // TaalRecorder's own limit is set slightly above this as a second backstop.
        private const val PREVIEW_MAX_SECONDS = 120

        // Scratch WAV TaalRecorder insists on writing; deleted after every preview and swept
        // on screen open in case the app was killed mid-preview.
        private const val PREVIEW_FILE_PREFIX = "preview_listen_"

        // Pre-layout fallback only (plot width not yet known) — same value/reasoning as the
        // Calibrated fork's DOWNSAMPLE_BUCKET_FALLBACK.
        private const val DOWNSAMPLE_BUCKET_FALLBACK = 88

        // Only push a new axis bound to the chart when it moved by more than this fraction —
        // the eased value converges asymptotically and sub-0.5% steps are invisible anyway.
        private const val AXIS_UPDATE_EPSILON_FRACTION = 0.005f

        // Same display-only pre-amp compensation as the Calibrated fork — the trace reflects
        // true acoustic level; the slider only changes loudness. See that fork's constant doc.
        private const val COMPENSATE_PREAMP_IN_DISPLAY = true

        // Same as the Calibrated fork.
        private const val TRACE_LINE_WIDTH_DP = 2.0f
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
        observeFilterForBpm()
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

    /**
     * Idle: the static scale legend. Recording: live diagnostics instead — the reported
     * sample rate, the measured mean peak RMS, and the applied axis scale, with an explicit
     * "min-clamped" marker when the clamp floor (not the measurement) is setting the axis.
     * Added after a study Samsung unit showed "scaling doesn't work" with no way to tell
     * from the screen whether time (wrong sample rate) or height (quiet input hitting
     * MIN_FULL_SCALE) was at fault — this caption answers that at a glance on-device.
     */
    private fun updateScaleCaption() {
        if (_binding == null) return
        binding.scaleCaption.text =
            if (viewModel.uiState.value == PcgScaleRecordingUiState.RECORDING) {
                val clampNote = if (amplitudeScale.isClampedAtMin()) " (MIN-CLAMPED: input very quiet)" else ""
                String.format(
                    "sr=%d Hz · peakRMS=%.4f · Y=±%.3f%s",
                    actualSampleRate.toInt(), amplitudeScale.typicalPeakAmplitude(), appliedFullScale, clampNote
                )
            } else {
                "1 large box = 1 s · 1 small box = 0.2 s · Y: auto (60% fill, RMS)"
            }
    }

    private fun setupPreAmpSlider() {
        showPreAmp(viewModel.preAmpDb.value ?: 10)

        binding.ampSlider.addOnChangeListener { _, value, _ ->
            val db = value.toInt()
            viewModel.setPreAmp(db)
            binding.ampLabel.text = "$db dB"
            taalRecorder?.setPreAmplification(db)
            // Safe mid-capture (no checkNotRecording guard), so the listen volume follows live.
            try { previewRecorder?.setPreAmplification(db) } catch (_: Exception) {}
        }
    }

    private fun showPreAmp(db: Int) {
        val v = db.coerceIn(0, 30)
        viewModel.setPreAmp(v)
        binding.ampSlider.value = v.toFloat()
        binding.ampLabel.text = "$v dB"
    }

    private fun setupFilterButtons() {
        val presetFilters = mapOf(
            binding.filterHeart to "HEART",
            binding.filterLungs to "LUNGS",
            binding.filterBowel to "BOWEL",
            binding.filterPregnancy to "PREGNANCY",
            binding.filterInfo to "FULL_BODY"
        )
        val allButtons = presetFilters.keys + binding.filterCustom

        // First open: Heart. Coming back (Saved Recordings, rebuilt view): the filter the user
        // last used, kept in the ViewModel.
        val lastUsed = viewModel.currentFilter.value ?: "HEART"
        val selectedButton = if (lastUsed == "CUSTOM") binding.filterCustom
            else presetFilters.entries.firstOrNull { it.value == lastUsed }?.key ?: binding.filterHeart
        allButtons.forEach { it.isSelected = false }
        selectedButton.isSelected = true
        viewModel.setFilter(if (selectedButton == binding.filterCustom) "CUSTOM" else presetFilters[selectedButton] ?: "HEART")
        binding.customRangePanel.visibility = if (selectedButton == binding.filterCustom) View.VISIBLE else View.GONE

        presetFilters.forEach { (button, name) ->
            button.setOnClickListener {
                allButtons.forEach { it.isSelected = false }
                button.isSelected = true
                viewModel.setFilter(name)
                binding.customRangePanel.visibility = View.GONE
                dismissKeyboard()
            }
        }

        binding.filterCustom.setOnClickListener {
            allButtons.forEach { it.isSelected = false }
            binding.filterCustom.isSelected = true
            viewModel.setFilter("CUSTOM")
            binding.customRangePanel.visibility = View.VISIBLE
        }

        setupCustomRangePanel()
    }

    /**
     * TAAL v3 (2026-12-22): BPM is heart-rate, so it is only shown for heart-family filters
     * (HEART, PREGNANCY, CUSTOM). For LUNGS, BOWEL and FULL_BODY it is hidden. INVISIBLE, not
     * GONE, so the row keeps its height and anything aligned to it stays in place.
     */
    private fun observeFilterForBpm() {
        viewModel.currentFilter.observe(viewLifecycleOwner) { filter ->
            binding.bpmText.visibility =
                if (isBpmFilter(filter)) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun isBpmFilter(filter: String?): Boolean =
        filter !in setOf("LUNGS", "BOWEL", "FULL_BODY")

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
                // Store what the user typed (no clamping), so the check before recording can
                // refuse 0 Hz or values above 24,000 Hz instead of silently recording at 1 Hz.
                viewModel.customLowCut = v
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
                viewModel.customHighCut = v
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
            // The broadcast fires for any USB device, so don't trust the event itself: read the
            // real state now and once more shortly after (the device list can lag the broadcast).
            override fun onTaalConnect() = refreshDeviceIconSoon()
            override fun onTaalDisconnect() = refreshDeviceIconSoon()
        })
        connectionReceiver?.register(requireContext())
    }

    private fun refreshDeviceIconSoon() {
        activity?.runOnUiThread { checkDeviceConnectionStatus() }
        view?.postDelayed({ checkDeviceConnectionStatus() }, 600)
    }

    private fun checkDeviceConnectionStatus() {
        val b = _binding ?: return
        val ctx = context ?: return
        val connected = try {
            com.musediagnostics.taal.utils.SurrUtils.isTaalDeviceConnected(ctx) ==
                com.musediagnostics.taal.utils.SurrUtils.ConnectionStatus.CONNECTED
        } catch (e: Exception) {
            false
        }
        b.deviceIcon.setColorFilter(Color.parseColor(if (connected) "#128CB2" else "#333333"))
    }

    private fun setupButtons() {
        binding.infoButton.setOnClickListener {
            val filterName = viewModel.currentFilter.value ?: "HEART"
            com.musediagnostics.taal.app.ui.recording.FilterPlacementDialog.newInstance(filterName)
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
                        // AudioRecord may hold it), then start shortly after. Back to OFF.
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

    private fun setFilterButtonsEnabled(enabled: Boolean) {
        val alpha = if (enabled) 1f else 0.4f
        listOf(
            binding.filterHeart,
            binding.filterLungs,
            binding.filterBowel,
            binding.filterPregnancy,
            binding.filterInfo,
            binding.filterCustom
        ).forEach {
            it.isEnabled = enabled
            it.alpha = alpha
        }
        if (!enabled) {
            binding.customRangePanel.visibility = View.GONE
        } else if (viewModel.currentFilter.value == "CUSTOM") {
            binding.customRangePanel.visibility = View.VISIBLE
        }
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
                    // Filters stay locked while the listen preview is running.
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
                low > 24000f || high > 24000f ->
                    "Low Cut and High Cut must be 24,000 Hz or less."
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
                setRecordingTime(300)
                setPlayback(false)
                setPreAmplification(viewModel.preAmpDb.value ?: 10)
                if (filterName == "CUSTOM") {
                    setCustomBandpass(
                        viewModel.customLowCut!!.toDouble(),
                        viewModel.customHighCut!!.toDouble()
                    )
                } else {
                    setPreFilter(PreFilter.valueOf(filterName))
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

                    // onSilentRecordingDetected defaults to a no-op in TaalRecorder.OnInfoListener
                    // (same call this app's production RecordingFragment made — see that
                    // file's comment for the false-positive history on this hardware).
                    // Ported from stemz-app's PcgScaleRecordingFragment, which never
                    // overrides this callback: the "Ready to Capture" dialog proved
                    // unreliable/false-positive in testing and was intentionally dropped here.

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
            liveDisplayFilter = newLiveDisplayFilter(actualSampleRate)
            appliedFullScale = PcgAmplitudeScale.DEFAULT_INITIAL_FULL_SCALE
            binding.pcgScaleWaveformView.chart.axisLeft.axisMinimum = -appliedFullScale
            binding.pcgScaleWaveformView.chart.axisLeft.axisMaximum = appliedFullScale

            resetChartToDummyData()
            binding.pcgScaleWaveformView.chart.moveViewToX(0f)
            binding.pcgScaleWaveformView.syncGridToChart()
            startAudioMonitor()
            taalRecorder?.start()

        } catch (e: Exception) {
            // The USB mic can still be mid-release right after the listen preview was switched
            // off: retry ONCE shortly after before surfacing an error.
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

    // ───── Pre-record "listen" preview (TAAL v3, 2026-12-22: ported from stemz-app e4c4be4) ─────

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
            if (blank || low == null || high == null || low <= 0f || high <= 0f || low > 24000f || high > 24000f || low >= high) {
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
                when (filterName) {
                    "CUSTOM" -> setCustomBandpass(
                        viewModel.customLowCut!!.toDouble(), viewModel.customHighCut!!.toDouble()
                    )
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
        liveDisplayFilter = newLiveDisplayFilter(rate)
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

        // Display-only live Clean Graph: the scaler and the trace both see the cleaned signal,
        // so the 60%-fill target is measured on what is actually drawn.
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
        // Leaving the screen / app to background / screen off: listen preview always OFF.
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
        // Keep the pre-amp the user chose (starts at 10 dB in the ViewModel).
        showPreAmp(viewModel.preAmpDb.value ?: 10)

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
