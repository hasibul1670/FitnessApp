package nodomain.freeyourgadget.gadgetbridge.activities.welcome

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryActivityV2
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityZenpulseWelcomeBinding

class ZenPulseWelcomeActivity : AbstractGBActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        init(this, NO_ACTIONBAR)
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        val binding = ActivityZenpulseWelcomeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.welcomeExplore.setOnClickListener { complete() }
        binding.welcomeConnect.setOnClickListener {
            complete()
            startActivity(Intent(this, DiscoveryActivityV2::class.java))
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = complete()
        })
    }

    private fun complete() {
        GBApplication.getPrefs().preferences.edit()
            .putBoolean("first_run", false)
            .putBoolean("permission_pestering", false)
            .apply()
        finish()
    }
}
