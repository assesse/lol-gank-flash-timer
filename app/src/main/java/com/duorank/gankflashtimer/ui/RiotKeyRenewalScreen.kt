package com.duorank.gankflashtimer.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.duorank.gankflashtimer.BuildConfig
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.domain.KeyCaptureDecision
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import com.duorank.gankflashtimer.domain.RiotPortalSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val RIOT_PORTAL_URL = "https://developer.riotgames.com/"
private const val RIOT_LOGIN_URL = "https://developer.riotgames.com/login"
private const val RIOT_PORTAL_HOST = "developer.riotgames.com"
private const val RIOT_LOG_TAG = "RiotWebView"

private const val CLEAR_REGEN_FLAG_JS = """
(function() {
  try { sessionStorage.removeItem('agy_regen_requested_at'); } catch (e) {}
})();
"""

private const val PROBE_RIOT_PORTAL_JS = """
(function() {
  if (!window.__agyRegenHooked) {
    window.__agyRegenHooked = true;
    var markRegen = function() {
      try { sessionStorage.setItem('agy_regen_requested_at', String(Date.now())); } catch (e) {}
    };
    document.addEventListener('click', function(ev) {
      var el = ev.target;
      if (!el || !el.closest) return;
      var btn = el.closest('button, input[type="submit"], a');
      if (!btn) return;
      var txt = (btn.innerText || btn.value || '').trim();
      if (/regenerate/i.test(txt)) { markRegen(); }
    }, true);
    document.addEventListener('submit', function(ev) {
      var form = ev.target;
      if (!form || !form.querySelectorAll) return;
      var hasRegen = false;
      var items = form.querySelectorAll('button, input[type="submit"], a');
      for (var i = 0; i < items.length; i++) {
        var t = (items[i].innerText || items[i].value || '').trim();
        if (/regenerate/i.test(t)) { hasRegen = true; break; }
      }
      if (hasRegen || form.querySelector('.g-recaptcha, [data-sitekey]')) {
        markRegen();
      }
    }, true);
  }

  var re = /RGAPI-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/i;
  var hasLoginLink = !!document.querySelector('a[href="/login"], a[href$="/login"]');
  var apiKey = '';
  var byId = document.querySelector('#apikey');
  if (byId) {
    var iv = byId.value || byId.getAttribute('value') || '';
    var im = iv.match(re);
    if (im) apiKey = im[0];
  }
  if (!apiKey) {
    var inputs = document.querySelectorAll('input, textarea');
    for (var i = 0; i < inputs.length; i++) {
      var val = inputs[i].value || inputs[i].getAttribute('value') || '';
      var m = val.match(re);
      if (m) { apiKey = m[0]; break; }
    }
  }
  if (!apiKey) {
    var clipNodes = document.querySelectorAll('[data-clipboard-text]');
    for (var c = 0; c < clipNodes.length; c++) {
      var cv = clipNodes[c].getAttribute('data-clipboard-text') || '';
      var cm = cv.match(re);
      if (cm) { apiKey = cm[0]; break; }
    }
  }
  if (!apiKey) {
    var codeNodes = document.querySelectorAll('code, pre');
    for (var d = 0; d < codeNodes.length; d++) {
      var cdv = (codeNodes[d].innerText || codeNodes[d].textContent || '');
      var cdm = cdv.match(re);
      if (cdm) { apiKey = cdm[0]; break; }
    }
  }
  if (!apiKey) {
    var bodyText = (document.body && document.body.innerText) || '';
    var bm = bodyText.match(re);
    if (bm) apiKey = bm[0];
  }
  var hasRegenBtn = false;
  var btns = document.querySelectorAll('button, input[type="submit"], a');
  for (var j = 0; j < btns.length; j++) {
    var bt = (btns[j].innerText || btns[j].value || '').trim();
    if (/regenerate/i.test(bt)) { hasRegenBtn = true; break; }
  }
  var hasCaptcha = !!document.querySelector('.g-recaptcha, [data-sitekey], iframe[src*="recaptcha"], iframe[src*="hcaptcha"]');
  var hasRegenerateForm = hasRegenBtn || hasCaptcha;
  var hasLogout = !!document.querySelector('a[href="/logout"], a[href*="/logout"]');
  var loggedIn = !hasLoginLink && (!!apiKey || hasRegenerateForm || hasLogout);
  var expiryText = '';
  var scope = document.querySelector('.page-content') || document.body;
  if (scope) {
    var cand = scope.querySelectorAll('p, span, div, small, strong, label');
    for (var k = 0; k < cand.length; k++) {
      var t = (cand[k].innerText || '').replace(/\s+/g, ' ').trim();
      if (t && t.length < 140 && /expires|expired/i.test(t) && cand[k].children.length <= 2) {
        expiryText = t;
        break;
      }
    }
  }
  var regenRequestedRecently = false;
  try {
    var ts = parseInt(sessionStorage.getItem('agy_regen_requested_at') || '0', 10);
    regenRequestedRecently = ts > 0 && (Date.now() - ts) <= 120000;
  } catch (e) {}
  return JSON.stringify({
    loggedIn: loggedIn,
    hasLoginLink: hasLoginLink,
    apiKey: apiKey,
    expiryText: expiryText,
    hasRegenerateForm: hasRegenerateForm,
    regenRequestedRecently: regenRequestedRecently
  });
})();
"""

private const val MOBILE_CLEANUP_JS = """
(function() {
  var styleId = 'agy-riot-mobile-style';
  if (!document.getElementById(styleId)) {
    var style = document.createElement('style');
    style.id = styleId;
    style.textContent = [
      '.site-navbar, .alert-top, .alert-system, footer, .site-footer, .hero--home { display: none !important; }',
      'html, body { background: #070B12 !important; color: #F1F5F9 !important; margin: 0 !important; padding: 0 !important; overflow-x: hidden !important; }',
      '.page { background: #070B12 !important; margin: 0 !important; padding: 0 !important; min-height: auto !important; }',
      '.page-content { background: #070B12 !important; padding: 10px !important; margin: 0 !important; max-width: 100% !important; box-sizing: border-box !important; }',
      '.panel, .card, .well, .page-content form { background: #121C2C !important; color: #F1F5F9 !important; border: 1px solid #23324A !important; border-radius: 12px !important; width: 100% !important; max-width: 100% !important; box-sizing: border-box !important; padding: 12px !important; margin: 8px 0 !important; box-shadow: none !important; }',
      '.page-content h1, .page-content h2, .page-content h3, .page-content h4, .page-content p, .page-content label, .page-content span { color: #F1F5F9 !important; word-break: break-word !important; }',
      '.page-content input[type="text"], .page-content input[type="password"], .page-content input#apikey { width: 100% !important; min-height: 44px !important; background: #162133 !important; color: #F1F5F9 !important; border: 1px solid #334155 !important; border-radius: 8px !important; padding: 8px 10px !important; font-size: 13px !important; box-sizing: border-box !important; }',
      '.page-content button, .page-content input[type="submit"], .page-content .btn { min-height: 44px !important; border-radius: 10px !important; font-weight: 700 !important; margin-top: 6px !important; }',
      '.g-recaptcha, [data-sitekey] { max-width: 100% !important; overflow-x: auto !important; margin: 12px 0 !important; }'
    ].join('\n');
    (document.head || document.documentElement).appendChild(style);
  }

  var pageContent = document.querySelector('.page-content');
  if (pageContent) {
    var hasBtn = function(el) {
      if (!el) return false;
      var items = el.querySelectorAll('button, input[type="submit"], a');
      for (var i = 0; i < items.length; i++) {
        var t = (items[i].innerText || items[i].value || '').trim();
        if (/regenerate/i.test(t)) return true;
      }
      return !!el.querySelector('.g-recaptcha, [data-sitekey]');
    };
    var anchor = pageContent.querySelector('#apikey')
      || pageContent.querySelector('input[value^="RGAPI-"]')
      || pageContent.querySelector('.g-recaptcha, [data-sitekey]');
    if (!anchor) {
      var bs = pageContent.querySelectorAll('button, input[type="submit"], a');
      for (var j = 0; j < bs.length; j++) {
        var bt = (bs[j].innerText || bs[j].value || '').trim();
        if (/regenerate/i.test(bt)) { anchor = bs[j]; break; }
      }
    }
    if (anchor) {
      var target = anchor;
      var node = anchor;
      while (node && node !== pageContent) {
        var cls = (node.className && typeof node.className === 'string') ? node.className : '';
        var tag = (node.tagName || '').toLowerCase();
        if (tag === 'form' || cls.indexOf('panel') >= 0 || cls.indexOf('card') >= 0 || cls.indexOf('row') >= 0) {
          target = node;
          if (hasBtn(node)) break;
        }
        node = node.parentElement;
      }
      var keep = new Set();
      var p = target;
      while (p && p !== pageContent) {
        keep.add(p);
        p = p.parentElement;
      }
      var walkHide = function(container) {
        var children = container.children;
        for (var c = 0; c < children.length; c++) {
          var ch = children[c];
          if (ch === target) continue;
          if (keep.has(ch)) {
            walkHide(ch);
          } else {
            if (!ch.getAttribute('data-agy-hidden')) {
              ch.setAttribute('data-agy-hidden', '1');
              ch.style.setProperty('display', 'none', 'important');
            }
          }
        }
      };
      walkHide(pageContent);
      if (!window.__agyScrolledTop) {
        window.__agyScrolledTop = true;
        window.scrollTo(0, 0);
      }
    }
  }
})();
"""

private const val RESTORE_MOBILE_CLEANUP_JS = """
(function() {
  var st = document.getElementById('agy-riot-mobile-style');
  if (st && st.parentNode) st.parentNode.removeChild(st);
  var hidden = document.querySelectorAll('[data-agy-hidden="1"]');
  for (var i = 0; i < hidden.length; i++) {
    hidden[i].removeAttribute('data-agy-hidden');
    hidden[i].style.removeProperty('display');
  }
  window.__agyScrolledTop = false;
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSavedKey by rememberUpdatedState(currentSavedKey)
    val latestOnKeyCaptured by rememberUpdatedState(onKeyCaptured)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(RIOT_PORTAL_URL) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var hasSubmitted by remember { mutableStateOf(false) }
    var hasAutoRedirectedToLogin by remember { mutableStateOf(false) }
    var launchedExternalBrowser by remember { mutableStateOf(false) }
    var mobileCleanMode by remember { mutableStateOf(true) }
    var portalSnapshot by remember { mutableStateOf<RiotPortalSnapshot?>(null) }
    var initialPortalKey by remember { mutableStateOf<String?>(null) }
    var sawPortalWithoutKey by remember { mutableStateOf(false) }
    var candidateKey by remember { mutableStateOf<String?>(null) }
    var hintText by remember {
        mutableStateOf("캡차 체크 후 [REGENERATE API KEY]만 누르면 자동으로 저장·검증되고 메인 화면으로 돌아갑니다.")
    }
    var hintIsHighlight by remember { mutableStateOf(false) }

    val submitKey: (String) -> Unit = { raw ->
        val clean = RiotKeyExtractor.extractFirstKey(raw) ?: raw.trim()
        if (!hasSubmitted && clean.isNotEmpty()) {
            hasSubmitted = true
            runCatching { webViewRef?.evaluateJavascript(CLEAR_REGEN_FLAG_JS, null) }
            runCatching { CookieManager.getInstance().flush() }
            latestOnKeyCaptured(clean)
        }
    }

    val processPortalSnapshot: (WebView, String?) -> Unit = { wv, rawResult ->
        if (!hasSubmitted) {
            val snapshot = RiotKeyExtractor.parsePortalSnapshot(rawResult)
            if (snapshot != null) {
                portalSnapshot = snapshot

                if (RiotKeyExtractor.shouldAutoRedirectToLogin(snapshot, hasAutoRedirectedToLogin)) {
                    hasAutoRedirectedToLogin = true
                    hintText = "모바일 포털에서 숨겨진 로그인 화면으로 자동 이동합니다..."
                    hintIsHighlight = true
                    wv.loadUrl(RIOT_LOGIN_URL)
                } else {
                    if (mobileCleanMode && (snapshot.isLoggedIn || snapshot.hasRegenerateForm || snapshot.apiKey != null)) {
                        wv.evaluateJavascript(MOBILE_CLEANUP_JS, null)
                    }

                    if (snapshot.isLoggedIn && snapshot.apiKey == null) {
                        sawPortalWithoutKey = true
                    }

                    val detected = snapshot.apiKey
                    if (detected != null) {
                        if (initialPortalKey == null) {
                            initialPortalKey = detected
                        }
                        when (
                            RiotKeyExtractor.decideDomCapture(
                                detectedKey = detected,
                                savedKey = latestSavedKey,
                                initialPortalKey = initialPortalKey,
                                regenRequestedRecently = snapshot.regenRequestedRecently,
                                sawPortalWithoutKey = sawPortalWithoutKey
                            )
                        ) {
                            KeyCaptureDecision.AUTO_APPLY -> submitKey(detected)
                            KeyCaptureDecision.CANDIDATE_READY -> {
                                candidateKey = detected
                                hintText = "키 감지됨 (${RiotKeyExtractor.maskKey(detected)}) · 캡차 후 [REGENERATE API KEY]를 누르면 자동 저장·검증되고 메인으로 돌아갑니다."
                                hintIsHighlight = true
                            }
                            KeyCaptureDecision.SAME_AS_SAVED -> {
                                candidateKey = null
                                hintText = "캡차 체크 후 [REGENERATE API KEY]만 누르면 자동으로 저장·검증되고 메인 화면으로 돌아갑니다."
                                hintIsHighlight = false
                            }
                            KeyCaptureDecision.IGNORE -> Unit
                        }
                    } else if (snapshot.hasLoginLink && hasAutoRedirectedToLogin) {
                        hintText = "로그인이 필요합니다. 상단 [로그인] 또는 [크롬] 버튼을 눌러 로그인해 주세요."
                        hintIsHighlight = true
                    } else if (snapshot.isLoggedIn) {
                        hintText = "캡차 체크 후 [REGENERATE API KEY]만 누르면 자동으로 저장·검증되고 메인 화면으로 돌아갑니다."
                        hintIsHighlight = false
                    }
                }
            }
        }
    }

    val readClipboardText: () -> String? = {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
    }

    val openInChromeCustomTab: () -> Unit = {
        launchedExternalBrowser = true
        runCatching {
            CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(RIOT_LOGIN_URL))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RIOT_LOGIN_URL)))
            }.onFailure {
                launchedExternalBrowser = false
                Toast.makeText(context, "외부 브라우저를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    // Auto-check clipboard when returning from Chrome Custom Tab
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && launchedExternalBrowser && !hasSubmitted) {
                launchedExternalBrowser = false
                val clipKey = RiotKeyExtractor.extractFirstKey(readClipboardText())
                when (RiotKeyExtractor.decideClipboardCapture(clipKey, latestSavedKey)) {
                    KeyCaptureDecision.AUTO_APPLY -> {
                        if (clipKey != null) submitKey(clipKey)
                    }
                    KeyCaptureDecision.SAME_AS_SAVED -> {
                        hintText = "복사한 키가 기존 키와 같습니다. 재발급 후 다시 복사해 주세요."
                        hintIsHighlight = false
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    // Poll portal DOM for login status, expiry info, mobile cleanup, and newly regenerated RGAPI-... keys
    LaunchedEffect(webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        while (isActive && !hasSubmitted) {
            delay(600L)
            val host = runCatching { Uri.parse(currentUrl).host?.lowercase() }.getOrNull().orEmpty()
            if (host.contains("auth.riotgames.com") || host.contains("authenticate.riotgames.com")) {
                hintText = "Riot 계정 로그인 화면입니다. 로그인을 완료하면 자동으로 API 키 화면으로 이동합니다."
                hintIsHighlight = false
                continue
            }
            if (host != RIOT_PORTAL_HOST) continue

            wv.evaluateJavascript(PROBE_RIOT_PORTAL_JS) { rawResult ->
                processPortalSnapshot(wv, rawResult)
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
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Riot 키",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HextechColors.HextechGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.HextechGold.copy(alpha = 0.16f))
                        .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable {
                            hintText = "Riot 로그인 화면으로 이동합니다..."
                            hintIsHighlight = false
                            webViewRef?.loadUrl(RIOT_LOGIN_URL)
                        }
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "로그인",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.HextechGold
                    )
                }
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { openInChromeCustomTab() }
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "크롬",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (mobileCleanMode) HextechColors.CosmicCyan.copy(alpha = 0.2f)
                            else HextechColors.SurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (mobileCleanMode) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            val next = !mobileCleanMode
                            mobileCleanMode = next
                            val host = runCatching { Uri.parse(currentUrl).host?.lowercase() }.getOrNull()
                            if (host == RIOT_PORTAL_HOST) {
                                webViewRef?.evaluateJavascript(
                                    if (next) MOBILE_CLEANUP_JS else RESTORE_MOBILE_CLEANUP_JS,
                                    null
                                )
                            }
                        }
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (mobileCleanMode) "정리 ON" else "정리 OFF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (mobileCleanMode) HextechColors.CosmicCyan else HextechColors.TextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable {
                            val wv = webViewRef
                            if (wv != null && wv.canGoBack()) wv.goBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { webViewRef?.reload() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("↻", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = HextechColors.CosmicCyan)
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

        // Native parsed portal status & concise instruction strip
        val expiryLabel = RiotKeyExtractor.formatPortalExpiryLabel(portalSnapshot?.expiryText)
        val portalKeyMasked = portalSnapshot?.apiKey?.let { RiotKeyExtractor.maskKey(it) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (hintIsHighlight) HextechColors.WarningBg else HextechColors.SurfaceCard)
                .border(
                    width = 0.5.dp,
                    color = if (hintIsHighlight) HextechColors.HextechGold.copy(alpha = 0.5f) else HextechColors.BorderSubtle
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (portalKeyMasked != null || expiryLabel != null) {
                val metaParts = buildList {
                    if (portalKeyMasked != null) add("현재 키: $portalKeyMasked")
                    if (expiryLabel != null) add(expiryLabel)
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (expiryLabel != null && "만료됨" in expiryLabel) {
                        HextechColors.DangerCrimson
                    } else {
                        HextechColors.CosmicCyan
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = hintText,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = if (hintIsHighlight) HextechColors.HextechGold else HextechColors.TextSecondary
            )
        }

        // Embedded Riot Developer Portal WebView
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                if (BuildConfig.DEBUG) {
                    WebView.setWebContentsDebuggingEnabled(true)
                }
                WebView(ctx).apply {
                    // Explicit MATCH_PARENT fixes blank gray compositing on newer Android WebView + Compose
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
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
                            val host = runCatching { Uri.parse(url.orEmpty()).host?.lowercase() }.getOrNull()
                            if (view != null && host == RIOT_PORTAL_HOST && !hasSubmitted) {
                                view.evaluateJavascript(PROBE_RIOT_PORTAL_JS) { rawResult ->
                                    processPortalSnapshot(view, rawResult)
                                }
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (BuildConfig.DEBUG) {
                                Log.e(
                                    RIOT_LOG_TAG,
                                    "onReceivedError main=${request?.isForMainFrame} url=${request?.url} code=${error?.errorCode} desc=${error?.description}"
                                )
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            if (BuildConfig.DEBUG) {
                                Log.e(
                                    RIOT_LOG_TAG,
                                    "onReceivedHttpError main=${request?.isForMainFrame} url=${request?.url} status=${errorResponse?.statusCode}"
                                )
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?
                        ) {
                            if (BuildConfig.DEBUG) {
                                Log.e(RIOT_LOG_TAG, "onReceivedSslError primaryError=${error?.primaryError}")
                            }
                            super.onReceivedSslError(view, handler, error)
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            if (BuildConfig.DEBUG) {
                                Log.e(RIOT_LOG_TAG, "onRenderProcessGone didCrash=${detail?.didCrash()}")
                            }
                            return false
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_clipboard),
                        contentDescription = null,
                        tint = HextechColors.CosmicCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "클립보드 키 적용",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.CosmicCyan
                    )
                }
            }
        }
    }
}
