package app.spotwall

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import app.spotwall.ui.Onboarding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spotwall.auth.AuthRepository
import app.spotwall.ui.LoginScreen
import app.spotwall.ui.NowPlayingScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        handleIntent(intent)

        setContent {
            val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
            val failed by vm.loginFailed.collectAsStateWithLifecycle()
            val settings by vm.settings.state.collectAsStateWithLifecycle()
            // The walkthrough runs on first launch and can be reopened from Settings or the login screen.
            var tourOpen by rememberSaveable { mutableStateOf(false) }
            val login = { startActivity(Intent(Intent.ACTION_VIEW, vm.beginLogin())) }
            val finishTour = {
                tourOpen = false
                vm.settings.setSeenIntro(true)
            }

            Box(Modifier.fillMaxSize()) {
                when {
                    loggedIn -> NowPlayingScreen(vm, onLogout = vm::logout, onShowIntro = { tourOpen = true })
                    !settings.seenIntro -> Onboarding(vm.isConfigured, false, failed, onLogin = {
                        vm.settings.setSeenIntro(true)
                        login()
                    }, onFinish = finishTour)
                    else -> LoginScreen(vm.isConfigured, failed, onLogin = login, onTour = { tourOpen = true })
                }
                if (tourOpen) {
                    Onboarding(vm.isConfigured, loggedIn, failed, onLogin = {
                        finishTour()
                        login()
                    }, onFinish = finishTour)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.setActive(true)
        // Immersive: the view is meant to sit on a desk or wall, so hide system bars.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStop() {
        vm.setActive(false)
        super.onStop()
    }

    private fun handleIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "spotwall" && data.host == "callback") {
            intent.data = null
            vm.handleRedirect(data)
        }
    }
}
