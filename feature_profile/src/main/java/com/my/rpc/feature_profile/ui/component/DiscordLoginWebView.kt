/*
 *
 *  ******************************************************************
 *  *  * Copyright (C) 2022
 *  *  * DiscordLoginWebView.kt is part of Rpc
 *  *  *  and can not be copied and/or distributed without the express
 *  *  * permission of yzziK(Vaibhav)
 *  *  *****************************************************************
 *
 *
 */

package com.my.rpc.feature_profile.ui.component

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

const val JS_SNIPPET =
    "javascript:(function()%7Bvar%20i%3Ddocument.createElement('iframe')%3Bdocument.body.appendChild(i)%3Balert(i.contentWindow.localStorage.token.slice(1,-1))%7D)()"

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun DiscordLoginWebView(
    desktopMode: Boolean = false,
    modifier: Modifier = Modifier,
    onLoginCompleted: (String) -> Unit,
) {
    val url = "https://discord.com/login"
    AndroidView(modifier = modifier, factory = {
        WebView(it).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            webViewClient = object : WebViewClient() {

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(
                    webView: WebView,
                    url: String,
                ): Boolean {
                    stopLoading()
                    if (url.endsWith("/app")) {
                        loadUrl(JS_SNIPPET)
                        visibility = View.GONE
                    }
                    return false
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    if (desktopMode) {
                        /*
                            A desktop UA alone is not enough: discord.com
                            declares viewport width=device-width and switches
                            its layout by CSS width, so on a phone-width
                            WebView it keeps the mobile layout without the
                            QR panel. Rewrite the viewport meta to a desktop
                            width so the page lays out (and re-renders) as
                            the desktop site.
                         */
                        view.evaluateJavascript(DESKTOP_VIEWPORT_SCRIPT, null)
                    }
                }
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true

            if (desktopMode) {
                /*
                    QR code login: the QR panel only exists in the desktop
                    layout of discord.com/login, so present as a desktop
                    browser with a wide viewport. Pinch zoom stays enabled
                    so the QR code can be enlarged for scanning. Once the
                    code is approved on another device, the page completes
                    the login and navigates like a password login, so the
                    existing token extraction keeps working.
                 */
                settings.userAgentString = DESKTOP_USER_AGENT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
            } else if (android.os.Build.MANUFACTURER.equals(MOTOROLA, ignoreCase = true)) {
                /*
                    Motorola users are not able to sign into discord in a WebView:
                    This issue is the fault of how Motorola phones (on every model) form the WebKit UA,
                    which breaks Discord's UA parsing. This makes the browser unidentifiable.

                    see https://github.com/dead8309/Rpc/issues/345#issuecomment-2699729072
                 */
                settings.userAgentString = SAMSUNG_USER_AGENT
            }
            webChromeClient = object : WebChromeClient() {
                override fun onJsAlert(
                    view: WebView,
                    url: String,
                    message: String,
                    result: JsResult,
                ): Boolean {
                    onLoginCompleted(message)
                    visibility = View.GONE
                    return true
                }
            }
            loadUrl(url)
        }
    })
}
private const val MOTOROLA = "motorola"
private const val SAMSUNG_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; SM-S921U; Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Mobile Safari/537.363"
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Safari/537.36"
private const val DESKTOP_VIEWPORT_SCRIPT =
    "(function(){var m=document.querySelector('meta[name=\"viewport\"]');" +
        "if(m){m.setAttribute('content','width=1024');}})()"