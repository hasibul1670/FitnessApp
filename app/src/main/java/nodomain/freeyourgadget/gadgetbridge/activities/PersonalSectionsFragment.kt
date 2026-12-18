/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.activities

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.database.Band11DataExport
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.Band11BackgroundSync
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.charts.ActivityChartsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryActivityV2
import nodomain.freeyourgadget.gadgetbridge.activities.preferences.HealthConnectPreferencesActivity
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

class PersonalSectionsFragment : Fragment() {
    private val exportJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) export(it, csv = false)
    }

    private val exportCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) export(it, csv = true)
    }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ScrollView(requireContext()).apply {
            isFillViewport = true
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20))
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

    override fun onResume() {
        super.onResume()
        val list = (requireView() as ScrollView).getChildAt(0) as LinearLayout
        list.removeAllViews()
        if (requireArguments().getBoolean(HEALTH)) showHealth(list) else showSettings(list)
    }

    private fun showHealth(list: LinearLayout) {
        list.heading(R.string.myband_health)
        val band = savedBand()
        if (band == null) {
            list.caption(R.string.myband_health_empty)
            list.link(R.string.myband_pair, R.drawable.ic_devices_other) {
                startActivity(Intent(requireContext(), DiscoveryActivityV2::class.java))
            }
            return
        }
        val charts = band.deviceCoordinator.chartsProvider
        val supported = charts.getSupportedCharts(band).toSet()
        val preferred = listOf("activity", "stepsweek", "heartrate", "spo2", "sleep", "stress", "calories", "hrvstatus", "trainingreadiness")
        for (metric in (preferred + supported).distinct()) {
            if (metric == "overview" || metric !in supported) continue
            list.link(charts.getChartLabel(requireContext(), band, metric), charts.getChartIcon(metric)) {
                startActivity(Intent(requireContext(), ActivityChartsActivity::class.java)
                    .putExtra(GBDevice.EXTRA_DEVICE, band)
                    .putExtra(ActivityChartsActivity.EXTRA_SINGLE_FRAGMENT_NAME, metric))
            }
        }
        list.caption(R.string.myband_health_availability)
    }

    private fun showSettings(list: LinearLayout) {
        list.heading(R.string.myband_settings)
        list.addView(MaterialSwitch(requireContext()).apply {
            setText(R.string.myband_background_sync)
            minHeight = dp(54)
            isChecked = Band11BackgroundSync.isEnabled()
            setOnCheckedChangeListener { _, enabled ->
                Band11BackgroundSync.setEnabled(requireContext(), enabled)
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        list.caption(R.string.myband_background_sync_explanation)
        list.link(R.string.first_start_permissions_title, R.drawable.ic_shield) {
            startActivity(Intent(requireContext(), PermissionsActivity::class.java))
        }
        list.link(R.string.myband_preferences, R.drawable.ic_settings) {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        list.link(R.string.myband_backups, R.drawable.ic_settings_backup_restore) {
            startActivity(Intent(requireContext(), DataManagementActivity::class.java))
        }
        list.link(R.string.myband_export_json, R.drawable.ic_settings_backup_restore) {
            if (canExport()) exportJson.launch("MyBand-health.json")
        }
        list.link(R.string.myband_export_csv, R.drawable.ic_settings_backup_restore) {
            if (canExport()) exportCsv.launch("MyBand-health-csv.zip")
        }
        list.link(R.string.healthconnect_settings, R.drawable.ic_health) {
            startActivity(Intent(requireContext(), HealthConnectPreferencesActivity::class.java))
        }
        list.link(R.string.myband_notification_access, R.drawable.ic_settings_applications) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        list.link(R.string.myband_setup, R.drawable.ic_power_settings_new, ::showBackgroundGuide)
        list.link(R.string.myband_diagnostics, R.drawable.ic_show_chart, ::showDiagnostics)
        list.link(R.string.myband_about, R.drawable.ic_dashboard) {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }
    }

    private fun canExport(): Boolean {
        if (savedBand() != null) return true
        Toast.makeText(requireContext(), R.string.myband_health_empty, Toast.LENGTH_LONG).show()
        return false
    }

    private fun export(uri: Uri, csv: Boolean) {
        val band = savedBand() ?: return
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { Band11DataExport.write(context, uri, band, csv) }
                R.string.myband_export_complete
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                R.string.myband_export_failed
            }
            Toast.makeText(context, result, Toast.LENGTH_LONG).show()
        }
    }

    private fun showBackgroundGuide() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.myband_setup)
            .setMessage(R.string.myband_background_instructions)
            .setPositiveButton(R.string.myband_app_info) { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null)))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @android.annotation.SuppressLint("MissingPermission") // isEnabled is guarded by the runtime CONNECT check.
    private fun showDiagnostics() {
        val context = requireContext()
        val band = savedBand()
        val manager = context.getSystemService(BluetoothManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val connect = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val scanPermission = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION
        val scan = ContextCompat.checkSelfPermission(context, scanPermission) == PackageManager.PERMISSION_GRANTED
        val radioStatus = when {
            manager?.adapter == null -> getString(R.string.myband_unavailable)
            !connect -> getString(R.string.myband_permission_needed)
            manager.adapter.isEnabled -> getString(R.string.myband_enabled)
            else -> getString(R.string.myband_disabled)
        }
        val prefs = band?.let { GBApplication.getDeviceSpecificSharedPrefs(it.address) }
        val unknown = getString(R.string.myband_unavailable)
        val lines = getString(R.string.myband_diagnostics_report,
            BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT,
            radioStatus, if (scan) getString(R.string.myband_granted) else getString(R.string.myband_permission_needed),
            band?.getStateString(context) ?: unknown, band?.firmwareVersion ?: unknown,
            prefs?.getString("myband_auth_status", null) ?: unknown,
            formatTimestamp(prefs?.getLong("myband_auth_attempt", 0L) ?: 0L) ?: unknown,
            formatTimestamp(lastSaved(band)) ?: unknown,
            prefs?.getString("myband_last_sync_result", null) ?: unknown,
            prefs?.getInt("myband_files_processed", 0) ?: 0,
            prefs?.getInt("myband_files_failed", 0) ?: 0,
            if (power?.isIgnoringBatteryOptimizations(context.packageName) == true) getString(R.string.myband_disabled) else getString(R.string.myband_enabled)
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.myband_diagnostics)
            .setMessage(lines)
            .setPositiveButton(R.string.myband_share_diagnostics) { _, _ ->
                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines)
                startActivity(Intent.createChooser(share, getString(R.string.myband_share_diagnostics)))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun LinearLayout.heading(label: Int) {
        addView(TextView(context).apply {
            setText(label)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium)
            setPadding(0, dp(12), 0, dp(20))
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
    }

    private fun LinearLayout.caption(label: Int) {
        addView(TextView(context).apply {
            setText(label)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setPadding(0, dp(10), 0, dp(14))
        })
    }

    private fun LinearLayout.link(label: Int, icon: Int, action: () -> Unit) =
        link(getString(label), icon, action)

    private fun LinearLayout.link(label: String, icon: Int, action: () -> Unit) {
        addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            isAllCaps = false
            minHeight = dp(54)
            gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
            if (icon != 0) setIconResource(icon)
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val HEALTH = "health"

        @JvmStatic
        fun create(health: Boolean) = PersonalSectionsFragment().apply { arguments = bundleOf(HEALTH to health) }

        fun savedBand(): GBDevice? = GBApplication.app().deviceManager.devices
            .firstOrNull { it.type == DeviceType.MIBAND11 }

        fun lastSaved(band: GBDevice?): Long = band?.let {
            GBApplication.getDeviceSpecificSharedPrefs(it.address).getLong("myband_last_saved", 0L)
        } ?: 0L

        fun formatTimestamp(millis: Long): String? = if (millis > 0) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
        } else null
    }
}
