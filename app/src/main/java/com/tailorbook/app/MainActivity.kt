package com.tailorbook.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.ui.lock.LockScreen
import com.tailorbook.app.ui.lock.LockViewModel
import com.tailorbook.app.ui.navigation.AppNavHost
import com.tailorbook.app.ui.theme.TailorBookTheme
import com.tailorbook.app.work.Notifications
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** FragmentActivity (a ComponentActivity) so the fingerprint prompt can be shown. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var settingsRepo: SettingsRepository
    private val lockVm: LockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialFilter = intent?.getStringExtra(Notifications.EXTRA_FILTER)?.takeIf { it != "SETTINGS" }

        setContent {
            val settings by settingsRepo.settings.collectAsStateWithLifecycle(initialValue = null)
            val locked by lockVm.locked.collectAsStateWithLifecycle()
            val s = settings

            // Hide app content from the recent-apps preview and screenshots when the lock is on.
            LaunchedEffect(s?.lockEnabled) {
                if (s?.lockEnabled == true) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }

            TailorBookTheme(mode = s?.theme ?: com.tailorbook.app.data.ThemeMode.SYSTEM) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    // First frame: plain background until settings and lock state are known (no flash).
                    if (s != null && locked != null) {
                        // The app stays composed under the lock, so an open form is not lost.
                        AppNavHost(setupDone = s.setupDone, initialFilter = initialFilter)
                        if (locked == true) LockScreen(this@MainActivity, lockVm)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lockVm.onForeground()
    }

    override fun onStop() {
        super.onStop()
        // Don't treat the camera, gallery or share sheet as "leaving the app" for a long time:
        // the timeout setting decides whether to lock when we come back.
        lockVm.onBackground()
    }
}
