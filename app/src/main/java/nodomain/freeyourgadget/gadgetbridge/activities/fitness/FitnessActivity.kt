package nodomain.freeyourgadget.gadgetbridge.activities.fitness

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.Band11ForegroundSync
import java.text.DateFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

class FitnessActivity : AbstractGBActivity() {
    private lateinit var fitness: FitnessData
    private lateinit var content: LinearLayout
    private var loadJob: Job? = null
    private var settings = true
    private var range = "Last 7 days"
    private var dates = LocalDate.now().minusDays(6) to LocalDate.now()
    private val access = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { permissions ->
        if (permissions.intersect(FitnessData.readPermissions).isNotEmpty()) {
            fitness.prefs.edit { putBoolean("hc_connected", true); putBoolean("band_source", false) }
            FitnessSyncWorker.applySchedule(this)
            showSettings()
            sync()
        } else showSettings("Health Connect permissions were not granted.")
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        fitness.prefs.edit { putBoolean("notify", granted) }
        showSettings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fitness = FitnessData(this)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        if (intent.getBooleanExtra("history", false)) showHistory() else showSettings()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun page(title: String) {
        setTitle(title)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun heading(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            setPadding(0, dp(16), 0, dp(6))
        })
    }

    private fun line(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setPadding(0, dp(4), 0, dp(6))
        })
    }

    private fun action(text: String, block: () -> Unit) {
        content.addView(MaterialButton(this).apply {
            this.text = text
            minHeight = dp(48)
            setOnClickListener { block() }
        })
    }

    private fun toggle(label: String, checked: Boolean, update: (Boolean) -> Unit) {
        content.addView(MaterialSwitch(this).apply {
            text = label
            isChecked = checked
            minHeight = dp(48)
            setOnCheckedChangeListener { _, value -> update(value) }
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun showSettings(message: String? = null) {
        settings = true
        loadJob?.cancel()
        page("Fitness settings")
        heading("Data source")
        line(fitness.sourceName())
        if (fitness.lastSync > 0 && fitness.connected && !fitness.useBand)
            line("Last synced ${DateFormat.getDateTimeInstance().format(Date(fitness.lastSync))}")
        if (!fitness.connected || fitness.useBand) {
            val band = Band11ForegroundSync.savedBand()
            line(band?.getStateString(this) ?: "Band not paired")
            nodomain.freeyourgadget.gadgetbridge.activities.PersonalSectionsFragment
                .formatTimestamp(nodomain.freeyourgadget.gadgetbridge.activities.PersonalSectionsFragment.lastSaved(band))
                ?.let { line("Last saved $it") }
        }
        if (message != null) line(message)
        when (fitness.status) {
            HealthConnectClient.SDK_AVAILABLE -> {
                line("In Mi Fitness, connect Health Connect under Profile → Third-party data. Then grant ZenPulse read access.")
                action(if (fitness.connected) "Manage Health Connect permissions" else "Connect Health Connect") {
                    val client = fitness.client() ?: return@action
                    val permissions = FitnessData.readPermissions.toMutableSet()
                    if (fitness.canReadInBackground(client)) permissions.add(FitnessData.BACKGROUND)
                    if (fitness.canReadHistory(client)) permissions.add(FitnessData.HISTORY)
                    access.launch(permissions)
                }
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                line("Install or update Health Connect to connect Mi Fitness.")
                action("Open Health Connect setup") {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"))) }
                }
            }
            else -> line("Health Connect is unavailable on this Android device.")
        }
        if (fitness.connected) {
            action(if (fitness.useBand) "Use Mi Fitness through Health Connect" else "Use Smart Band 11 directly") {
                fitness.prefs.edit { putBoolean("band_source", !fitness.useBand) }
                FitnessSyncWorker.applySchedule(this)
                showSettings()
            }
            action("Disconnect Health Connect") {
                fitness.prefs.edit { putBoolean("hc_connected", false); remove("last_sync") }
                FitnessSyncWorker.applySchedule(this)
                showSettings("Disconnected. Permissions can also be removed in Android Health Connect settings.")
            }
        }
        toggle("Automatic sync", fitness.automatic) {
            fitness.prefs.edit { putBoolean("automatic", it) }
            FitnessSyncWorker.applySchedule(this)
            Band11ForegroundSync.setEnabled(it)
        }
        action("Sync now") { sync() }
        heading("Daily goals")
        val goals = fitness.goals
        line("${goals.steps} steps  ·  ${goals.meters / 1000.0} km  ·  ${goals.calories} kcal  ·  ${goals.minutes} min")
        action("Edit goals and step length") { editGoals() }
        toggle("Display distance in metres", fitness.showMeters) { value ->
            fitness.prefs.edit { putBoolean("unit_meters", value) }
        }
        toggle("Goal notifications", fitness.prefs.getBoolean("notify", false)) { value ->
            if (value && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else fitness.prefs.edit { putBoolean("notify", value) }
        }
        action("Activity history") { showHistory() }
    }

    private fun editGoals() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(8))
        }
        val goals = fitness.goals
        val values = listOf("Steps" to goals.steps, "Distance (metres)" to goals.meters,
            "Active calories (kcal)" to goals.calories, "Active time (minutes)" to goals.minutes,
            "Step length (cm)" to (fitness.stepLength * 100).toInt())
        val inputs = values.map { (label, value) ->
            val layout = TextInputLayout(this).apply { hint = label }
            TextInputEditText(layout.context).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(value.toString())
                layout.addView(this)
                fields.addView(layout)
            }
        }
        val dialog = MaterialAlertDialogBuilder(this).setTitle("Daily fitness goals")
            .setView(ScrollView(this).apply { addView(fields) })
            .setNegativeButton(android.R.string.cancel, null).setPositiveButton("Save", null).show()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val parsed = inputs.map { it.text.toString().toIntOrNull() }
            val ranges = listOf(1..100000, 1..200000, 1..15000, 1..1440, 10..250)
            val invalid = parsed.indices.firstOrNull { parsed[it] == null || parsed[it]!! !in ranges[it] }
            if (invalid != null) {
                inputs[invalid].error = "Enter ${ranges[invalid].first}–${ranges[invalid].last}"
                return@setOnClickListener
            }
            fitness.prefs.edit {
                listOf("steps", "meters", "calories", "minutes", "step_cm").zip(parsed)
                    .forEach { (name, value) -> putInt(name, requireNotNull(value)) }
            }
            dialog.dismiss()
            showSettings()
        }
    }

    private fun sync() {
        if (!fitness.connected || fitness.useBand) {
            val band = Band11ForegroundSync.savedBand()
            if (band != null) Band11ForegroundSync.requestSyncNow(band)
            showSettings(if (band != null) "Band sync requested." else "Pair your band in Device first.")
            return
        }
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            try {
                val today = LocalDate.now()
                val ok = fitness.sync(if (settings) today.minusDays(6) else dates.first, if (settings) today else dates.second)
                if (settings) {
                    val message = when {
                        !ok -> "Grant read access and connect Mi Fitness."
                        fitness.cached(today)?.hasData == true -> "Sync finished."
                        else -> "Mi Fitness has not exported today's activity yet."
                    }
                    showSettings(message)
                }
                else showHistory(if (ok) "Sync finished." else "No access to this range. Showing saved records.")
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (settings) showSettings("Sync unavailable. Check Health Connect permissions.")
                else showHistory("Sync unavailable. Showing saved data.")
            }
        }
    }

    private fun showHistory(message: String? = null) {
        settings = false
        loadJob?.cancel()
        page("Activity history")
        line(fitness.sourceName())
        if (message != null) line(message)
        action(range) { chooseRange() }
        action("Fitness settings") { showSettings() }
        if (fitness.connected && !fitness.useBand) action("Sync this range") { sync() }
        val target = content
        val currentDates = dates
        loadJob = lifecycleScope.launch {
            val band = Band11ForegroundSync.savedBand()
            val rows = mutableListOf<Pair<LocalDate, FitnessDay>>()
            var date = currentDates.first
            while (date <= currentDates.second) {
                val day = try {
                    if (fitness.connected && !fitness.useBand) fitness.cached(date) ?: FitnessDay()
                    else FitnessBandData.read(date, band)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    line("Some fitness records could not be loaded.")
                    break
                }
                rows.add(date to day)
                date = date.plusDays(1)
            }
            if (content !== target) return@launch
            val steps = rows.mapNotNull { it.second.steps }
            heading("Steps")
            content.addView(FitnessStepsChart(this@FitnessActivity,
                rows.takeLast(7).map { (date, day) -> date to day.steps }))
            if (steps.isNotEmpty()) {
                val weeklyTotals = rows.groupBy { (date, _) -> date.minusDays((date.dayOfWeek.value - 1).toLong()) }
                    .values.mapNotNull { week -> week.mapNotNull { it.second.steps }.takeIf { it.isNotEmpty() }?.sum() }
                line("Daily average ${number(steps.average())} · Best day ${number(steps.max())}")
                line("Average per week ${number(weeklyTotals.average())} · Step goal met ${steps.count { it >= fitness.goals.steps }} days")
            }
            heading("Daily records")
            rows.asReversed().forEach { (date, day) ->
                line(date.format(DateTimeFormatter.ofPattern("EEE, d MMM")))
                val meters = day.meters ?: fitness.estimatedDistance(day.steps)
                val distance = distanceText(meters, fitness.showMeters, day.meters == null)
                val goal = day.steps?.let { "${number(it * 100.0 / fitness.goals.steps)}% of step goal" } ?: "—"
                line("${day.steps?.let(::number) ?: "—"} steps · $distance · ${day.calories?.let(::number) ?: "—"} kcal")
                line("${durationText(day.stepActiveSeconds ?: day.walkingSeconds)} active time")
                line(goal)
            }
        }
    }

    private fun chooseRange() {
        val labels = arrayOf("Today", "Yesterday", "Last 7 days", "Last 30 days", "This month", "Custom date range")
        val today = LocalDate.now()
        MaterialAlertDialogBuilder(this).setTitle("Date range").setItems(labels) { _, index ->
            if (index == 5) {
                pickDate(dates.first) { first ->
                    pickDate(today) { last ->
                        if (last < first || ChronoUnit.DAYS.between(first, last) > 365) {
                            showHistory("Choose an end date within 365 days of the start.")
                        } else {
                            dates = first to last
                            range = "${first} – ${last}"
                            showHistory()
                        }
                    }
                }
                return@setItems
            }
            range = labels[index]
            dates = when (index) {
                0 -> today to today
                1 -> today.minusDays(1).let { it to it }
                2 -> today.minusDays(6) to today
                3 -> today.minusDays(29) to today
                else -> today.withDayOfMonth(1) to today
            }
            showHistory()
        }.show()
    }

    private fun pickDate(initial: LocalDate, selected: (LocalDate) -> Unit) {
        DatePickerDialog(this, { _, year, month, day -> selected(LocalDate.of(year, month + 1, day)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
}

internal fun number(value: Number): String = NumberFormat.getIntegerInstance().format(value)
internal fun formatDecimal(value: Double): String = NumberFormat.getNumberInstance().apply {
    maximumFractionDigits = 2
}.format(value)

internal fun durationText(seconds: Long?): String = seconds?.let {
    String.format(Locale.ROOT, "%02d:%02d:%02d", it / 3600, it / 60 % 60, it % 60)
} ?: "—"

internal fun distanceText(meters: Double?, inMeters: Boolean, estimated: Boolean): String {
    if (meters == null) return "—"
    val value = if (inMeters || meters < 1000) "${number(meters)} m" else "${formatDecimal(meters / 1000)} km"
    return if (estimated) "$value (estimated)" else value
}

internal class FitnessStepsChart(context: android.content.Context, days: List<Pair<LocalDate, Long?>>) :
    LinearLayout(context) {
    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        addView(FitnessBars(context, days.map { it.second }), LayoutParams(-1, (78 * density).toInt()))
        val labels = LinearLayout(context).apply { orientation = HORIZONTAL }
        val weekdays = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
        for ((date, count) in days) {
            val weekday = date.format(weekdays)
            val value = count?.let(::number) ?: "—"
            val column = LinearLayout(context).apply {
                orientation = VERTICAL
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription = if (count == null) "$weekday, no steps recorded" else "$weekday, $value steps"
            }
            for (label in listOf(weekday, value)) {
                column.addView(AppCompatTextView(context).apply {
                    text = label
                    gravity = android.view.Gravity.CENTER
                    maxLines = 1
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
                    setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LayoutParams(-1, (22 * density).toInt()))
            }
            labels.addView(column, LayoutParams(0, -2, 1f))
        }
        addView(labels)
    }
}

private class FitnessBars(context: android.content.Context, private val values: List<Long?>) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@FitnessBars, R.attr.tab_pill)
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val ceiling = maxOf(values.filterNotNull().maxOrNull() ?: 0, 1)
        val column = width.toFloat() / values.size
        values.forEachIndexed { index, value ->
            if (value != null) {
                brush.alpha = if (index == values.lastIndex) 255 else 150
                val top = height - (value.toFloat() / ceiling * height).coerceAtLeast(2f)
                canvas.drawRoundRect(column * (index + .25f), top, column * (index + .75f), height.toFloat(),
                    4f, 4f, brush)
            }
        }
    }
}
