package com.duorank.gankflashtimer.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.duorank.gankflashtimer.domain.KeyCaptureDecision
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val RIOT_PORTAL_URL = "https://developer.riotgames.com/"
private const val RIOT_PORTAL_HOST = "developer.riotgames.com"

private const val DETECT_RIOT_KEY_JS = """
(function() {
  var re = /RGAPI-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/i;
  var inputs = document.querySelectorAll('input, textarea');
  for (var i = 0; i < inputs.length; i++) {
    var val = inputs[i].value || inputs[i].getAttribute('value') || '';
    var m = val.match(re);
    if (m) return m[0];
  }
  var text = (document.body && document.body.innerText) || '';
  var bm = text.match(re);
  return bm ? bm[0] : '';
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RiotKeyRenewalScreen(
    currentSavedKey: String,
    onKeyCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val latestSavedKey by rememberUpdatedState(currentSavedKey)
    val latestOnKeyCaptured by rememberUpdatedState(onKeyCaptured)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(RIOT_PORTAL_URL) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var hasSubmitted by remember { mutableStateOf(false) }
    var initialPortalKey by remember { mutableStateOf<String?>(null) }
    var candidateKey by remember { mutableStateOf<String?>(null) }
    var hintText by remember {
        mutableStateOf("로그인 세션은 유지됩니다. 캡차 체크 후 [REGENERATE API KEY]를 누르면 자동 저장됩니다.")
    }
    var hintIsHighlight by remember { mutableStateOf(false) }

    val submitKey: (String) -> Unit = { raw ->
        val clean = RiotKeyExtractor.extractFirstKey(raw) ?: raw.trim()
        if (!hasSubmitted && clean.isNotEmpty()) {
            hasSubmitted = true
            runCatching { CookieManager.getInstance().flush() }
            latestOnKeyCaptured(clean)
        }
    }

    val readClipboardText: () -> String? = {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    // Listen for clipboard copies (e.g., user clicks Riot portal's COPY button)
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            if (hasSubmitted) return@OnPrimaryClipChangedListener
            val clipKey = RiotKeyExtractor.extractFirstKey(readClipboardText())
            when (RiotKeyExtractor.decideClipboardCapture(clipKey, latestSavedKey)) {
                KeyCaptureDecision.AUTO_APPLY -> {
                    if (clipKey != null) submitKey(clipKey)
                }
                KeyCaptureDecision.SAME_AS_SAVED -> {
                    hintText = "복사한 키가 기존 키와 같습니다. [REGENERATE API KEY] 후 다시 복사해 주세요."
                    hintIsHighlight = false
                }
                else -> Unit
            }
        }
        runCatching { cm?.addPrimaryClipChangedListener(listener) }
        onDispose {
            runCatching { cm?.removePrimaryClipChangedListener(listener) }
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    // Poll developer.riotgames.com DOM every second for newly regenerated RGAPI-... keys
    LaunchedEffect(webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        while (isActive && !hasSubmitted) {
            delay(1000L)
            val host = runCatching { Uri.parse(currentUrl).host?.lowercase() }.getOrNull()
            if (host != RIOT_PORTAL_HOST) continue
            wv.evaluateJavascript(DETECT_RIOT_KEY_JS) { rawResult ->
                if (hasSubmitted) return@evaluateJavascript
                val detected = RiotKeyExtractor.extractFirstKey(rawResult) ?: return@evaluateJavascript
                if (initialPortalKey == null) {
                    initialPortalKey = detected
                }
                when (RiotKeyExtractor.decideDomCapture(detected, latestSavedKey, initialPortalKey)) {
                    KeyCaptureDecision.AUTO_APPLY -> submitKey(detected)
                    KeyCaptureDecision.CANDIDATE_READY -> {
                        candidateKey = detected
                        hintText = "키 감지됨 (${RiotKeyExtractor.maskKey(detected)}) · 새 키로 발급했다면 아래 버튼을 누르거나 [REGENERATE]하세요."
                        hintIsHighlight = true
                    }
                    KeyCaptureDecision.SAME_AS_SAVED -> {
                        candidateKey = null
                        hintText = "현재 표시된 키가 기존 키와 같습니다. 캡차 체크 후 [REGENERATE API KEY]를 눌러주세요."
                        hintIsHighlight = false
                    }
                    KeyCaptureDecision.IGNORE -> Unit
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HextechColors.BgObsidian)
            .safeDrawingPadding()
            .imePadding()
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(HextechColors.SurfaceDark)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Riot API 키 갱신",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HextechColors.HextechGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable {
                            val wv = webViewRef
                            if (wv != null && wv.canGoBack()) wv.goBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { webViewRef?.reload() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("↻", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = HextechColors.CosmicCyan)
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = HextechColors.HextechGold,
                trackColor = HextechColors.SurfaceDark
            )
        }

        // Compact instruction / detection status strip
        Text(
            text = hintText,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = if (hintIsHighlight) HextechColors.HextechGold else HextechColors.TextSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .background(if (hintIsHighlight) HextechColors.WarningBg else HextechColors.SurfaceCard)
                .border(
                    width = 0.5.dp,
                    color = if (hintIsHighlight) HextechColors.HextechGold.copy(alpha = 0.5f) else HextechColors.BorderSubtle
                )
                .padding(horizontal = 12.dp, vertical = 7.dp)
        )

        // Embedded Riot Developer Portal WebView
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: android.graphics.Bitmap?
                        ) {
                            if (!url.isNullOrBlank()) currentUrl = url
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) currentUrl = url
                            runCatching { CookieManager.getInstance().flush() }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val scheme = request?.url?.scheme?.lowercase()
                            return scheme != "http" && scheme != "https"
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress
                        }
                    }

                    loadUrl(RIOT_PORTAL_URL)
                    webViewRef = this
                }
            }
        )

        // Bottom quick-apply bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(HextechColors.SurfaceDark)
                .border(width = 0.5.dp, color = HextechColors.BorderSubtle)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val detected = candidateKey
            if (detected != null) {
                Button(
                    onClick = { submitKey(detected) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HextechColors.HextechGold,
                        contentColor = Color(0xFF0A0E14)
                    )
                ) {
                    Text(
                        text = "✓ 감지된 키 적용 (${RiotKeyExtractor.maskKey(detected)})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val clipKey = RiotKeyExtractor.extractFirstKey(readClipboardText())
                    if (clipKey != null) {
                        submitKey(clipKey)
                    } else {
                        Toast.makeText(context, "클립보드에 RGAPI- 키가 없습니다.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "📋 클립보드 키 적용",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.CosmicCyan
                )
            }
        }
    }
}
