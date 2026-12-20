/*  Copyright (C) 2023-2026 Arjan Schrijver, José Rebelo

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package nodomain.freeyourgadget.gadgetbridge.activities

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.MenuProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.watchfaces.WatchFacesActivity
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardCalendarActivity
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardEditModeController
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardEvent
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardGridBinder
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardNoticesController
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardUiState
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardUndoAction
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardViewModel
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.GridDragController
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.WidgetGridLayout
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.WidgetInstanceSettingsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.WidgetPickerActivity
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.showVariantPreviews
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryActivityV2
import nodomain.freeyourgadget.gadgetbridge.databinding.FragmentDashboardBinding
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceManager
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.Band11ForegroundSync
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.State
import nodomain.freeyourgadget.gadgetbridge.util.BarShade
import nodomain.freeyourgadget.gadgetbridge.util.DateTimeUtils
import nodomain.freeyourgadget.gadgetbridge.util.kotlin.getDevice
import nodomain.freeyourgadget.gadgetbridge.widgets.DashboardQuery
import nodomain.freeyourgadget.gadgetbridge.widgets.PlacedWidget
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetGrid
import java.time.ZoneId
import java.util.Date
import android.widget.LinearLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessActivity
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessBandData
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessStepsChart
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessData
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessDay
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.FitnessGoalNotifications
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.distanceText
import nodomain.freeyourgadget.gadgetbridge.activities.fitness.number
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.GoalRingsView
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetDataScope
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Hosts the widget grid: date header, calendar/settings menu, and the grid the [DashboardGridBinder] renders the
 * placed widgets into, driven by [DashboardViewModel]. In edit mode, the widgets can be moved, added, changed and
 * deleted.
 */
class DashboardFragment : Fragment(), MenuProvider, HeaderShadePage, DashboardGridBinder.Callbacks {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private var binder: DashboardGridBinder? = null
    private lateinit var dragController: GridDragController
    private val viewModel: DashboardViewModel by viewModels { DashboardViewModel.Factory }

    private var noticesController: DashboardNoticesController? = null
    private var editModeController: DashboardEditModeController? = null

    private var receiverRegistered = false
    private var snackbar: Snackbar? = null
    private var lastItems: List<PlacedWidget> = emptyList()
    private var activityRequest: Pair<LocalDate, String?>? = null
    private var activityJob: Job? = null

    private val pickWidget = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) return@registerForActivityResult
        val typeId = data.getStringExtra(WidgetPickerActivity.EXTRA_TYPE_ID) ?: return@registerForActivityResult
        val variantId = data.getStringExtra(WidgetPickerActivity.EXTRA_VARIANT_ID) ?: return@registerForActivityResult
        viewModel.onWidgetPicked(typeId, variantId)
    }

    private val calendarLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val timeMillis = result.data!!.getLongExtra(DashboardCalendarActivity.EXTRA_TIMESTAMP, 0)
            if (timeMillis != 0L) {
                viewModel.onDaySelected(timeMillis)
            }
        }
    }

    private val widgetSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onSettingsClosed()
    }

    private data class HomeHealth(val fitness: FitnessDay = FitnessDay(), val heart: Int? = null,
                                  val oxygen: Int? = null)
    private var dailyHealth = HomeHealth()
    private var liveHeart: Int? = null
    private var liveHeartDate: LocalDate? = null
    private var liveBand: GBDevice? = null
    private var fitnessSyncJob: Job? = null

    private fun updateLiveBand() {
        val band = PersonalSectionsFragment.savedBand()?.takeIf { it.state == State.INITIALIZED }
        if (band?.address == liveBand?.address) return
        liveBand?.let { GBApplication.deviceService(it).onEnableRealtimeSteps(false) }
        liveHeart = null
        liveHeartDate = null
        liveBand = band
        band?.let { GBApplication.deviceService(it).onEnableRealtimeSteps(true) }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                "nodomain.freeyourgadget.gadgetbridge.band11.TODAY" -> {
                    if (liveBand?.address != intent.getDevice()?.address || liveBand == null) return
                    intent.getIntExtra("heartRate", 0).takeIf { it in 20..250 }?.let {
                        liveHeart = it
                        liveHeartDate = LocalDate.now()
                    }
                    if (viewModel.uiState.value.isToday) _binding?.let { displayDailyActivity(it, dailyHealth) }
                }
                GBApplication.ACTION_NEW_DATA -> {
                    intent.getDevice()?.let(viewModel::onNewData)
                    renderBand()
                    renderDailyActivity(viewModel.uiState.value.date, force = true)
                }
                GBDevice.ACTION_DEVICE_CHANGED, DeviceManager.ACTION_DEVICES_CHANGED -> {
                    if (isResumed) updateLiveBand()
                    renderBand()
                    renderDailyActivity(viewModel.uiState.value.date)
                }
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentDashboardBinding.inflate(inflater, container, false)
        _binding = binding
        lastItems = emptyList()
        activityRequest = null
        binding.dailyActivityRetry.setOnClickListener { renderDailyActivity(viewModel.uiState.value.date, force = true) }
        binding.fitnessSettings.setOnClickListener { startActivity(Intent(requireContext(), FitnessActivity::class.java)) }
        binding.fitnessHistory.setOnClickListener {
            startActivity(Intent(requireContext(), FitnessActivity::class.java).putExtra("history", true))
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val data = FitnessData(requireContext())
                    if (data.automatic) syncFitness()
                    delay(60_000)
                }
            }
        }
        val configuration = resources.configuration
        if (configuration.screenWidthDp < 350 || configuration.fontScale >= 1.3f) {
            binding.bandInfo.orientation = LinearLayout.VERTICAL
            binding.bandInfo.gravity = android.view.Gravity.START
            binding.bandControls.orientation = LinearLayout.VERTICAL
        }
        val ringSize = ((configuration.screenWidthDp - 64).coerceIn(190, 252) * resources.displayMetrics.density).toInt()
        binding.activityRingFrame.layoutParams = binding.activityRingFrame.layoutParams.apply {
            width = ringSize
            height = ringSize
        }

        editModeController = DashboardEditModeController(
            requireActivity() as AppCompatActivity,
            binding,
            viewModel,
        ) { snackbar?.dismiss() }
        noticesController = DashboardNoticesController(
            requireContext(),
            binding.dashboardNotices,
            onRestoreClassicDesign = viewModel::onRestoreClassicDesign,
            onEdit = ::startEditing,
            onAddWidgets = { address ->
                pickWidget.launch(
                    Intent(requireContext(), WidgetPickerActivity::class.java)
                        .putExtra(WidgetPickerActivity.EXTRA_NEW_DEVICE, address)
                )
            },
            onDismissMigration = viewModel::onDismissMigrationNotice,
            onDismissNewWidgets = viewModel::onDismissNewWidgetsNotice,
        )

        binding.dashboardEditBar.setBackgroundColor(MaterialColors.getColor(binding.dashboardEditBar, R.attr.main_bar_bg))
        ViewCompat.setOnApplyWindowInsetsListener(binding.dashboardEditBar) { bar, insets ->
            bar.updatePadding(bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            insets
        }
        binding.bandWatchFaces.setOnClickListener {
            startActivity(Intent(requireContext(), WatchFacesActivity::class.java))
        }
        binding.dashboardDiscard.setOnClickListener { editModeController?.confirmDiscard() }
        binding.dashboardAddWidget.setOnClickListener { viewModel.onAddWidgetClicked() }
        binding.dashboardDone.setOnClickListener { editModeController?.finish() }

        binder = DashboardGridBinder(binding.dashboardGrid).apply {
            callbacks = this@DashboardFragment
            columns = WidgetGrid.columnsForWidth(resources.configuration.screenWidthDp)
        }
        dragController = GridDragController(
            binding.dashboardGrid,
            binding.dashboardScroll,
            binder!!,
        ) { arrangement ->
            viewModel.onArrange(arrangement)
        }

        binding.arrowLeft.setOnClickListener { viewModel.onPreviousDay() }
        binding.arrowRight.setOnClickListener { viewModel.onNextDay() }

        // The pager resumes only the visible page
        requireActivity().addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        observeViewModel()
        viewModel.onColumnsChanged(binder!!.columns)

        val filter = IntentFilter()
        filter.addAction(GBApplication.ACTION_NEW_DATA)
        filter.addAction(GBDevice.ACTION_DEVICE_CHANGED)
        filter.addAction(DeviceManager.ACTION_DEVICES_CHANGED)
        filter.addAction("nodomain.freeyourgadget.gadgetbridge.band11.TODAY")
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(receiver, filter)
        receiverRegistered = true

        return binding.root
    }

    override fun onResume() {
        super.onResume()
        updateLiveBand()
        renderBand()
        renderDailyActivity(viewModel.uiState.value.date, force = true)
        if (viewModel.consumeStartEditingRequest()) {
            startEditing()
        } else {
            editModeController?.startIfEditing()
        }
    }

    override fun onPause() {
        liveBand?.let { GBApplication.deviceService(it).onEnableRealtimeSteps(false) }
        liveBand = null
        super.onPause()
    }

    override fun onDestroyView() {
        editModeController?.onDestroyView(requireActivity().isChangingConfigurations)
        if (receiverRegistered) {
            LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(receiver)
            receiverRegistered = false
        }
        editModeController = null
        noticesController = null
        binder = null
        _binding = null
        super.onDestroyView()
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
        menuInflater.inflate(R.menu.dashboard_menu, menu)
    }

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        return when (menuItem.itemId) {
            R.id.dashboard_show_calendar -> {
                val intent = Intent(requireActivity(), DashboardCalendarActivity::class.java)
                val date = viewModel.uiState.value.date
                intent.putExtra(
                    DashboardCalendarActivity.EXTRA_TIMESTAMP,
                    date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                )
                calendarLauncher.launch(intent)
                true
            }

            R.id.dashboard_edit -> {
                startEditing()
                true
            }

            R.id.dashboard_settings -> {
                startActivity(Intent(requireActivity(), DashboardPreferencesActivity::class.java))
                true
            }

            else -> false
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> render(state) }
                }
                launch {
                    viewModel.events.collect { event -> handleEvent(event) }
                }
            }
        }
    }

    private fun render(state: DashboardUiState) {
        val binding = _binding ?: return
        val binder = binder ?: return
        binder.cardsEnabled = state.settings.cardsEnabled
        binder.dashboardShowAllDevices = state.settings.showAllDevices
        binder.dashboardDeviceList = state.settings.deviceAddresses
        binder.timestamp = DashboardQuery.forDay(state.date).timeTo

        val items = state.items.map { it.placed }.filterNot {
            it.instance.typeId in setOf(
                "today", "goals", "steps", "activetime", "distance", "calories", "activecalories",
                "trainingload", "vo2max", "last_activity", "bodyenergy",
            )
        }
        if (items != lastItems) {
            lastItems = items
            binder.submitItems(items)
        }
        binder.submitStates(state.items.associate { it.instanceId to it.state })

        binding.bandCard.visibility = if (state.editState == null) View.VISIBLE else View.GONE
        binding.activityCard.visibility = binding.bandCard.visibility
        binding.fitnessDetails.visibility = binding.bandCard.visibility
        renderDailyActivity(state.date)
        renderDate(state, binding)
        noticesController?.submit(state.notices)
        binding.dashboardDiscard.isEnabled = state.editState?.canDiscard == true
        binder.editing = state.editState != null

        if (state.editState != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            editModeController?.start()
        }
    }

    private fun renderDailyActivity(date: LocalDate, force: Boolean = false) {
        val binding = _binding ?: return
        val band = PersonalSectionsFragment.savedBand()
        val request = date to band?.address
        val sameRequest = request == activityRequest
        if (!force && sameRequest) return
        activityRequest = request
        activityJob?.cancel()
        val data = FitnessData(requireContext())
        val healthConnect = data.connected && !data.useBand
        if (band == null && !healthConnect) {
            displayDailyActivity(binding, status = R.string.zenpulse_activity_pair)
            return
        }
        if (!sameRequest) {
            dailyHealth = HomeHealth()
            displayDailyActivity(binding, status = R.string.zenpulse_activity_loading)
        }
        activityJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val scope = WidgetDataScope(DashboardQuery.forDay(date), listOfNotNull(band))
                val samples = band?.let { scope.allSamples(it) }.orEmpty()
                val day = if (healthConnect) data.cached(date) ?: FitnessDay() else FitnessBandData.read(date, band, samples)
                val heart = samples.maxByOrNull { if (it.heartRate in 20..250) it.timestamp else Int.MIN_VALUE }
                    ?.heartRate?.takeIf { it in 20..250 }
                val oxygen = if (band == null) null else scope.db { db ->
                    val session = db.daoSession
                    val end = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond() - 1
                    val coordinator = band.deviceCoordinator
                    if (coordinator.supportsSpo2(band)) coordinator.getSpo2SampleProvider(band, session)
                        ?.getAllSamples(scope.dayStart * 1000, end * 1000 + 999)?.filter { it.spo2 in 1..100 }
                        ?.maxByOrNull { it.timestamp }?.spo2 else null
                }
                dailyHealth = HomeHealth(day, heart, oxygen)
                displayDailyActivity(binding, dailyHealth)
                if (date == LocalDate.now()) FitnessGoalNotifications.check(requireContext(), data, date, day)
                val week = (6L downTo 0L).map { offset ->
                    val selected = date.minusDays(offset)
                    val count = when {
                        offset == 0L -> day.steps
                        healthConnect -> data.cached(selected)?.steps
                        else -> FitnessBandData.read(selected, band).steps
                    }
                    selected to count
                }
                binding.fitnessWeekGraph.removeAllViews()
                binding.fitnessWeekGraph.addView(FitnessStepsChart(requireContext(), week))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                org.slf4j.LoggerFactory.getLogger(javaClass).warn("Could not load daily activity", e)
                displayDailyActivity(binding, status = R.string.zenpulse_activity_error)
            }
        }
    }

    private fun displayDailyActivity(binding: FragmentDashboardBinding, health: HomeHealth = HomeHealth(),
                                     status: Int? = null) {
        val data = FitnessData(requireContext())
        val goals = data.goals
        val day = health.fitness
        val steps = day.steps
        val calories = day.calories
        val freshHeart = liveHeart.takeIf { viewModel.uiState.value.isToday && liveHeartDate == LocalDate.now() }
        binding.dailyHeart.text = (freshHeart ?: health.heart)?.let { "$it bpm" } ?: getString(R.string.stats_empty_value)
        binding.dailyOxygen.text = health.oxygen?.let { "$it%" } ?: getString(R.string.stats_empty_value)
        val stepFraction = steps?.let { it.toFloat() / goals.steps }
        val calorieFraction = calories?.let { it.toFloat() / goals.calories }
        val activeSeconds = day.stepActiveSeconds ?: day.walkingSeconds ?: 0L.takeIf { steps == 0L }
        val activeFraction = activeSeconds?.let { it.toFloat() / (goals.minutes * 60) }
        val numbers = NumberFormat.getIntegerInstance()
        binding.dailyActivitySteps.text = steps?.let {
            resources.getQuantityString(R.plurals.fitness_step_value, it.toInt(), numbers.format(it))
        } ?: getString(R.string.stats_empty_value)
        binding.dailyActivityTime.text = activeSeconds?.div(60)?.let {
            resources.getQuantityString(R.plurals.fitness_minutes_value, it.toInt(), numbers.format(it))
        }
            ?: getString(R.string.stats_empty_value)
        binding.dailyActivityTime.contentDescription = "${binding.dailyActivityTime.text} active time"
        binding.dailyActivityGoal.text = "${number(goals.steps)} steps  ·  ${goals.minutes} min  ·  ${goals.calories} kcal"
        binding.dailyActivityGoal.visibility = View.VISIBLE
        val energy = calories?.let { getString(R.string.zenpulse_energy, numbers.format(it)) }
        binding.dailyActivityCalories.text = energy ?: getString(R.string.stats_empty_value)
        binding.dailyActivityCalories.contentDescription = if (energy != null && calorieFraction != null) {
            getString(R.string.zenpulse_energy_accessibility, energy, NumberFormat.getPercentInstance().format(calorieFraction))
        } else {
            null
        }
        binding.dailyActivityStatus.text = status?.let { getString(it) }.orEmpty()
        binding.dailyActivityStatus.visibility = if (status == null) View.GONE else View.VISIBLE
        binding.dailyActivityRetry.visibility = if (status == R.string.zenpulse_activity_error) View.VISIBLE else View.GONE
        val meters = day.meters ?: data.estimatedDistance(steps)
        val distance = distanceText(meters, data.showMeters, day.meters == null)
        val distanceGoal = distanceText(goals.meters.toDouble(), data.showMeters, false)
        binding.fitnessDailyMetrics.text = getString(R.string.fitness_distance_goal, distance, distanceGoal)
        binding.fitnessSource.text = data.sourceName()
        val ringColors = listOf(R.color.zenpulse_ring_steps, R.color.zenpulse_ring_time, R.color.zenpulse_ring_calories)
            .map { androidx.core.content.ContextCompat.getColor(requireContext(), it) }
        val surface = MaterialColors.getColor(binding.activityCard, com.google.android.material.R.attr.colorSurfaceContainerLow)
        val neutral = MaterialColors.getColor(binding.activityCard, com.google.android.material.R.attr.colorOnSurface)
        listOf(binding.dailyActivitySteps, binding.dailyActivityTime, binding.dailyActivityCalories)
            .zip(ringColors).forEach { (label, color) ->
                label.setTextColor(if (androidx.core.graphics.ColorUtils.calculateContrast(color, surface) >= 4.5) color else neutral)
            }
        binding.dailyActivityRings.setRings(ringColors.zip(listOf(stepFraction, activeFraction, calorieFraction))
            .map { (color, fraction) -> GoalRingsView.Ring(color, fraction ?: -1f) })
    }

    private fun renderBand() {
        val binding = _binding ?: return
        val band = PersonalSectionsFragment.savedBand()
        val fitnessSource = FitnessData(requireContext())
        val synced = if (fitnessSource.connected && !fitnessSource.useBand) fitnessSource.lastSync
            else PersonalSectionsFragment.lastSaved(band)
        binding.bandLastSaved.visibility = View.VISIBLE
        binding.bandLastSaved.text = if (synced > 0) {
            val local = Instant.ofEpochMilli(synced).atOffset(ZoneOffset.ofHours(6))
            val timestamp = DateTimeFormatter.ofPattern("dd MMM yyyy · h:mm a", Locale.ENGLISH).format(local)
            getString(R.string.fitness_sync_stamp, timestamp)
        } else getString(R.string.fitness_no_sync)
        binding.bandStatus.setTextColor(MaterialColors.getColor(binding.bandStatus, com.google.android.material.R.attr.colorOnSurfaceVariant))
        if (band == null) {
            binding.bandStatus.setText(R.string.myband_home_not_paired)
            binding.bandAction.isEnabled = true
            val fitness = FitnessData(requireContext())
            val viaHealthConnect = fitness.connected && !fitness.useBand
            binding.bandAction.setText(if (viaHealthConnect) R.string.myband_sync else R.string.myband_pair)
            binding.bandAction.setOnClickListener {
                if (viaHealthConnect) syncFitness(manual = true)
                else startActivity(Intent(requireContext(), DiscoveryActivityV2::class.java))
            }
            return
        }

        val state = band.getStateString(requireContext())
        val battery = band.getBatteryLevel(0)
        val ready = band.state == State.INITIALIZED
        if (ready) binding.bandStatus.setTextColor(MaterialColors.getColor(binding.bandStatus, R.attr.tab_pill))
        binding.bandStatus.text = if (ready && battery in 0..100) {
            getString(R.string.myband_status_parts, state, getString(R.string.myband_battery, battery))
        } else state
        binding.bandAction.isEnabled = true
        binding.bandAction.setText(R.string.myband_sync)
        binding.bandAction.setOnClickListener {
            val fitness = FitnessData(requireContext())
            if (fitness.connected && !fitness.useBand) syncFitness(manual = true)
            else Band11ForegroundSync.requestSyncNow(band)
        }
    }

    private fun syncFitness(manual: Boolean = false) {
        val binding = _binding ?: return
        val data = FitnessData(requireContext())
        if (!data.connected || data.useBand || fitnessSyncJob?.isActive == true) return
        fitnessSyncJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val today = LocalDate.now()
                val start = if (data.lastSync == 0L) today.minusDays(6) else today.minusDays(1)
                if (data.sync(start, today)) {
                    renderBand()
                    renderDailyActivity(viewModel.uiState.value.date, force = true)
                    if (manual && data.cached(today)?.hasData != true) {
                        Snackbar.make(binding.root, "Mi Fitness has not exported today's activity yet.", Snackbar.LENGTH_LONG).show()
                    }
                }
                else if (manual) Snackbar.make(binding.root, "Connect Mi Fitness and grant Health Connect access.", Snackbar.LENGTH_LONG).show()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (manual) Snackbar.make(binding.root, "Sync unavailable. Showing saved data.", Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun renderDate(state: DashboardUiState, binding: FragmentDashboardBinding) {
        if (state.isToday) {
            binding.dashboardDate.text = requireContext().getString(R.string.activity_summary_today)
            binding.arrowRight.isEnabled = false
        } else {
            val date = Date.from(state.date.atStartOfDay(ZoneId.systemDefault()).toInstant())
            binding.dashboardDate.text = DateTimeUtils.formatDate(date, DateUtils.FORMAT_SHOW_WEEKDAY)
            binding.arrowRight.isEnabled = true
        }
    }

    private fun handleEvent(event: DashboardEvent) {
        if (_binding == null) return
        when (event) {
            is DashboardEvent.WidgetAdded -> {
                binding.dashboardGrid.post {
                    if (_binding == null) return@post
                    binder?.cardOf(event.instanceId)?.doOnLayout { card ->
                        binding.dashboardScroll.smoothScrollTo(0, binding.dashboardGrid.top + card.top)
                    }
                    binder?.highlight(event.instanceId)
                }
            }

            DashboardEvent.OpenWidgetPicker -> {
                pickWidget.launch(Intent(requireContext(), WidgetPickerActivity::class.java))
            }

            DashboardEvent.NoWidgetsAvailable -> {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.widgets_add_widget)
                    .setMessage(R.string.no_supported_devices_found)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }

            is DashboardEvent.ShowUndo -> showUndo(event.action)

            is DashboardEvent.OpenWidgetSettings -> widgetSettingsLauncher.launch(
                WidgetInstanceSettingsActivity.createIntent(requireContext(), event.columns, event.instance)
            )
        }
    }

    private fun showUndo(action: DashboardUndoAction) {
        if (_binding == null) return
        val message = when (action) {
            DashboardUndoAction.DELETE_WIDGET -> R.string.widgets_deleted
            DashboardUndoAction.RESTORE_CLASSIC_DESIGN -> R.string.dashboard_notice_design_restored
        }
        snackbar?.dismiss()
        snackbar = Snackbar.make(requireView(), message, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) {
                when (action) {
                    DashboardUndoAction.DELETE_WIDGET -> viewModel.onUndoDelete()
                    DashboardUndoAction.RESTORE_CLASSIC_DESIGN -> viewModel.onUndoRestoreClassicDesign()
                }
            }
            .apply {
                if (action == DashboardUndoAction.DELETE_WIDGET) {
                    anchorView = binding.dashboardEditBar
                }
                show()
            }
    }

    private fun startEditing() {
        viewModel.onStartEditing()
        editModeController?.start()
    }

    override fun onLongPress(item: PlacedWidget, card: View) {
        startEditing()
        dragController.start(card)
    }

    override fun onEditClick(item: PlacedWidget, button: View) {
        val instanceId = item.instance.instanceId
        val popup = PopupMenu(requireContext(), button)
        popup.inflate(R.menu.dashboard_widget_edit_menu)
        popup.menu.findItem(R.id.dashboard_widget_variant).isVisible = item.widget.variants.size > 1
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.dashboard_widget_variant -> showVariantSheet(item)
                R.id.dashboard_widget_settings -> viewModel.onOpenSettings(instanceId)

                R.id.dashboard_widget_duplicate -> viewModel.onDuplicate(instanceId)

                R.id.dashboard_widget_delete -> viewModel.onDelete(instanceId)
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
        popup.show()
    }

    override fun onMove(item: PlacedWidget, offset: Int) {
        viewModel.onMove(item.instance.instanceId, offset)
    }

    /**
     * Shows the variants of [item] in a bottom sheet.
     */
    @SuppressLint("InflateParams")  // The bottom sheet sets the layout params of its content view
    private fun showVariantSheet(item: PlacedWidget) {
        val sheet = BottomSheetDialog(requireContext())
        val view = layoutInflater.inflate(R.layout.dashboard_widget_edit_sheet, null)

        view.findViewById<TextView>(R.id.dashboard_edit_title).text = item.widget.displayName(requireContext())
        val variants = view.findViewById<WidgetGridLayout>(R.id.dashboard_edit_variants)
        showVariantPreviews(variants, item.widget, item.variant.id) { variant ->
            viewModel.onVariantSelected(item.instance.instanceId, variant.id)
            sheet.dismiss()
        }

        sheet.setContentView(view)
        sheet.behavior.maxWidth = resources.displayMetrics.widthPixels
        sheet.behavior.skipCollapsed = true
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.show()
    }

    override fun getHeaderShade(): View? {
        val shade = _binding?.root?.findViewById<View>(R.id.dashboard_date_row_shade) ?: return null
        return if (BarShade.continuesToolbar(shade.context, R.attr.datestep_row_bg)) shade else null
    }
}
