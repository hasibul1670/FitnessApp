package nodomain.freeyourgadget.gadgetbridge.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityAuthKeyBinding
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceCoordinator
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceCandidate
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.watches.MiBand11Coordinator
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.Band11Credentials
import nodomain.freeyourgadget.gadgetbridge.util.DeviceHelper
import nodomain.freeyourgadget.gadgetbridge.util.GB
import nodomain.freeyourgadget.gadgetbridge.util.kotlin.getParcelableCompat

class AuthKeyActivity : AbstractGBActivity() {
    private lateinit var binding: ActivityAuthKeyBinding
    private var deviceCandidate: GBDeviceCandidate? = null
    private var coordinator: DeviceCoordinator? = null
    private var secondaryAuthKeyPref: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthKeyBinding.inflate(layoutInflater)
        setContentView(binding.root)

        deviceCandidate = intent.getParcelableCompat<GBDeviceCandidate>(EXTRA_DEVICE_CANDIDATE)

        deviceCandidate?.let { candidate ->
            coordinator = DeviceHelper.getInstance().resolveDeviceType(candidate).deviceCoordinator
        }

        val existingBand = intent.getParcelableCompat<GBDevice>(EXTRA_BAND)
        if (existingBand != null) coordinator = existingBand.deviceCoordinator
        val band11 = coordinator is MiBand11Coordinator
        val address = existingBand?.address ?: deviceCandidate?.macAddress
        if (address == null || coordinator == null) {
            Toast.makeText(this, "Device info missing", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        title = getString(
            R.string.auth_key_activity_title_for,
            existingBand?.name ?: deviceCandidate?.name ?: getString(R.string.devicetype_unknown)
        )

        // Some devices need a second credential alongside the auth key - eg. Wear OS watches,
        // which will not complete the handshake without the identity of the paired phone.
        secondaryAuthKeyPref = coordinator?.secondaryAuthKeyPref
        secondaryAuthKeyPref?.let {
            binding.secondaryAuthKeyInputLayout.visibility = View.VISIBLE
            // The hint belongs on the layout, not on the edit text: that is what gives the
            // floating label, matching the auth key field above.
            coordinator?.secondaryAuthKeyHint?.takeIf { hint -> hint != 0 }?.let { hint ->
                binding.secondaryAuthKeyInputLayout.hint = getString(hint)
            }
        }

        if (band11) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            binding.authKeyEditText.isSaveEnabled = false
            binding.authKeyEditText.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                binding.authKeyEditText.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            }
            binding.authKeyExplanationText.setText(R.string.myband_key_instructions)
        } else deviceCandidate?.macAddress?.let { macAddress ->
            val sharedPrefs = GBApplication.getDeviceSpecificSharedPrefs(macAddress)
            val authKey = sharedPrefs.getString(DeviceSettingsPreferenceConst.PREF_AUTH_KEY, "")
            if (authKey?.isNotEmpty() == true) {
                binding.authKeyEditText.setText(authKey)
            }
            secondaryAuthKeyPref?.let { pref ->
                val secondary = sharedPrefs.getString(pref, "")
                if (secondary?.isNotEmpty() == true) {
                    binding.secondaryAuthKeyEditText.setText(secondary)
                }
            }
        }

        binding.submitAuthKeyButton.setOnClickListener {
            val authKey = binding.authKeyEditText.text.toString().trim()

            if (authKey.isEmpty()) {
                binding.authKeyInputLayout.error = getString(R.string.auth_key_required_message)
                return@setOnClickListener
            } else {
                // Clear error
                binding.authKeyInputLayout.error = null
            }

            val secondaryAuthKey = binding.secondaryAuthKeyEditText.text.toString().trim()

            if (secondaryAuthKeyPref != null && secondaryAuthKey.isEmpty()) {
                binding.secondaryAuthKeyInputLayout.error = getString(R.string.auth_key_required_message)
                return@setOnClickListener
            } else {
                binding.secondaryAuthKeyInputLayout.error = null
            }

            val valid = if (band11) Band11Credentials.isValid(authKey) else coordinator?.validateAuthKey(authKey) == true
            if (valid) {
                if (band11) {
                    try {
                        Band11Credentials.save(this, address, authKey)
                    } catch (_: Exception) {
                        binding.authKeyInputLayout.error = getString(R.string.myband_key_save_error)
                        return@setOnClickListener
                    }
                    binding.authKeyEditText.text?.clear()
                    if (existingBand != null) {
                        Toast.makeText(this, R.string.myband_key_saved, Toast.LENGTH_LONG).show()
                    }
                } else {
                    val sharedPrefs = GBApplication.getDeviceSpecificSharedPrefs(address)
                    sharedPrefs.edit { putString(DeviceSettingsPreferenceConst.PREF_AUTH_KEY, authKey) }
                    secondaryAuthKeyPref?.let { pref ->
                        sharedPrefs.edit { putString(pref, secondaryAuthKey) }
                    }
                }

                val resultIntent = Intent().putExtra(EXTRA_DEVICE_CANDIDATE_RESULT, deviceCandidate)
                setResult(RESULT_OK, resultIntent)
                finish()
            } else {
                binding.authKeyInputLayout.error = getString(R.string.invalid_auth_key_message)
            }
        }
    }


    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_auth_key, menu)
        val helpItem = menu.findItem(R.id.auth_key_help)
        helpItem?.isVisible = coordinator?.authHelp != null
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.auth_key_help -> {
                coordinator?.authHelp?.let { url ->
                    val intent = Intent(Intent.ACTION_VIEW, coordinator?.authHelp!!.toUri())
                    try {
                        startActivity(intent)
                    } catch (e: Exception) {
                        GB.toast(this, getString(R.string.cannot_open_help_url), Toast.LENGTH_SHORT, GB.ERROR, e)
                    }
                } ?: GB.toast(this, "No help URL available.", Toast.LENGTH_SHORT, GB.ERROR)
                true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    companion object {
        const val EXTRA_DEVICE_CANDIDATE = "EXTRA_DEVICE_CANDIDATE_FOR_AUTH"
        private const val EXTRA_BAND = "myband.existingBand"

        @JvmStatic
        fun editBand11Key(context: Context, device: GBDevice): Intent =
            Intent(context, AuthKeyActivity::class.java).putExtra(EXTRA_BAND, device)
        const val EXTRA_DEVICE_CANDIDATE_RESULT = "EXTRA_DEVICE_CANDIDATE_RESULT"

        fun newIntent(context: Context, deviceCandidate: GBDeviceCandidate): Intent {
            return Intent(context, AuthKeyActivity::class.java).apply {
                putExtra(EXTRA_DEVICE_CANDIDATE, deviceCandidate)
            }
        }
    }
}
