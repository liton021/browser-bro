package com.browserbro.app

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.browserbro.app.browser.BrowserController
import com.browserbro.app.browser.BrowserTab
import com.browserbro.app.ui.AiShellScreen
import com.browserbro.app.ui.BrowserBroTheme
import com.browserbro.app.ui.OnboardingScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BrowserBroTheme(darkTheme = true) {
                val viewModel: BrowserViewModel = viewModel()
                val onboardingComplete by viewModel.onboardingComplete.collectAsState()
                if (onboardingComplete) {
                    // AI-first: the app opens on the conversation.
                    AiShellScreen(viewModel = viewModel)
                } else {
                    OnboardingScreen(
                        onComplete = { name -> viewModel.completeOnboarding(name) }
                    )
                }
            }
        }
    }
}

/**
 * Renders the WebView for a given tab. The controller configures and wires
 * the WebView to the tab, including the page-finished callback.
 */
@Composable
fun WebViewHost(
    tab: BrowserTab,
    controller: BrowserController,
    onPageFinished: (BrowserTab, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        AndroidView(
            factory = { context ->
                // Reuse the tab's WebView so moving between the inline panel and
                // the full browser never reloads the page or loses scroll/input.
                controller.obtainWebView(context, tab, onPageFinished)
            },
            modifier = Modifier.fillMaxSize(),
            update = { controller.updateWebViewCallback(tab, onPageFinished) }
        )
    }
}
