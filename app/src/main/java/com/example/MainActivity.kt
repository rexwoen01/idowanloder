package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.extractor.SessionAndCaptchaGuard
import com.example.data.model.AdmFormatters
import com.example.data.model.AppTab
import com.example.ui.AdmViewModel
import com.example.ui.GlassVideoApp
import com.example.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val admViewModel: AdmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SessionAndCaptchaGuard.init(applicationContext)
        enableEdgeToEdge()
        handleShareIntent(intent)
        setContent {
            GlassVideoApp(viewModel = viewModel, admViewModel = admViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post {
            viewModel.checkClipboard()
        }
    }

    override fun onPause() {
        SessionAndCaptchaGuard.flushCookies()
        super.onPause()
    }

    override fun onStop() {
        SessionAndCaptchaGuard.flushCookies()
        super.onStop()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
            val url = urlRegex.find(sharedText)?.value
            if (url != null && AdmFormatters.isDirectFileUrl(url)) {
                viewModel.openFilesQueue()
                admViewModel.openNewEditor(prefillUrl = url)
            } else {
                viewModel.handleIncomingSharedText(sharedText)
            }
        }
    }
}
