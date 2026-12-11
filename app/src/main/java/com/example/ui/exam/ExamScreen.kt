package com.example.ui.exam

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay

@Composable
fun ExamScreen(
    examUrl: String,
    showExitDialog: Boolean,
    exitPasswordInput: String,
    exitPasswordError: Boolean,
    isCheatWarningActive: Boolean,
    cheatViolationCount: Int,
    alarmPasswordInput: String,
    alarmPasswordError: Boolean,
    onRequestExit: () -> Unit,
    onDismissExitDialog: () -> Unit,
    onExitPasswordChange: (String) -> Unit,
    onConfirmExit: () -> Unit,
    onAlarmPasswordChange: (String) -> Unit,
    onConfirmSilenceAlarm: () -> Unit,
    onConfirmExitFromAlarm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }

    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var hasLoadError by remember { mutableStateOf(false) }
    var errorDescription by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var backBlockedCount by remember { mutableIntStateOf(0) }
    var showBackBlockedNotice by remember { mutableStateOf(false) }

    // Disable system Back button during exam and show brief feedback
    BackHandler(enabled = true) {
        backBlockedCount += 1
        showBackBlockedNotice = true
    }

    LaunchedEffect(backBlockedCount) {
        if (backBlockedCount > 0) {
            delay(2200L)
            showBackBlockedNotice = false
        }
    }

    // Re-apply immersive mode whenever exit dialog closes
    LaunchedEffect(showExitDialog) {
        if (!showExitDialog) {
            activity?.let { enableImmersiveMode(it, view) }
        }
    }

    // Enforce FLAG_SECURE and Immersive Mode throughout the ExamScreen lifecycle
    DisposableEffect(activity, lifecycleOwner) {
        val currentActivity = activity
        if (currentActivity != null) {
            currentActivity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            enableImmersiveMode(currentActivity, view)
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && currentActivity != null) {
                currentActivity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                enableImmersiveMode(currentActivity, view)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (currentActivity != null) {
                currentActivity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                disableImmersiveMode(currentActivity, view)
            }
        }
    }

    // Cleanly dispose WebView on leaving ExamScreen
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ExamWebView(
            url = examUrl,
            onWebViewCreated = { webViewRef = it },
            onProgressChanged = { progress ->
                loadProgress = progress
                isLoading = progress < 100
            },
            onPageStarted = {
                isLoading = true
                hasLoadError = false
                errorDescription = null
            },
            onPageFinished = {
                isLoading = false
            },
            onPageError = { desc ->
                isLoading = false
                hasLoadError = true
                errorDescription = desc
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("exam_webview"),
        )

        if (isLoading && loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = Color.Transparent,
            )
        }

        if (hasLoadError) {
            ExamErrorOverlay(
                errorDetail = errorDescription,
                onRetry = {
                    hasLoadError = false
                    errorDescription = null
                    webViewRef?.reload() ?: Unit
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Compact floating 'Keluar' button in top-right corner with >= 48dp accessible touch target
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 8.dp, end = 8.dp),
        ) {
            Surface(
                onClick = onRequestExit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("exam_exit_button"),
                shape = CircleShape,
                color = Color(0xCC0F2544),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = stringResource(R.string.exam_exit_button_cd),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.exam_exit_button),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        // Subtle bottom pill when hardware/gesture Back is blocked
        AnimatedVisibility(
            visible = showBackBlockedNotice,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xE60E1726),
                contentColor = Color.White,
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = Color(0xFFF97066),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.exam_back_blocked_notice),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("back_blocked_notice"),
                    )
                }
            }
        }
        // Anti-cheat warning overlay when unauthorized exit/focus-loss is detected
        if (isCheatWarningActive) {
            ExamCheatWarningOverlay(
                violationCount = cheatViolationCount,
                passwordInput = alarmPasswordInput,
                isPasswordError = alarmPasswordError,
                onPasswordChange = onAlarmPasswordChange,
                onConfirmSilenceAlarm = onConfirmSilenceAlarm,
                onConfirmExitFromAlarm = onConfirmExitFromAlarm,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (showExitDialog) {
        ExitExamPasswordDialog(
            passwordInput = exitPasswordInput,
            isError = exitPasswordError,
            onPasswordChange = onExitPasswordChange,
            onDismiss = onDismissExitDialog,
            onConfirm = onConfirmExit,
        )
    }
}

@Composable
private fun ExamCheatWarningOverlay(
    violationCount: Int,
    passwordInput: String,
    isPasswordError: Boolean,
    onPasswordChange: (String) -> Unit,
    onConfirmSilenceAlarm: () -> Unit,
    onConfirmExitFromAlarm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    var passwordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .background(Color(0xE87A1212))
            .pointerInput(Unit) {}
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("cheat_warning_card"),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = colorScheme.surface),
            border = BorderStroke(2.dp, colorScheme.error),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.errorContainer,
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = colorScheme.error,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.exam_cheat_warning_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("cheat_warning_title"),
                )

                Text(
                    text = stringResource(R.string.exam_cheat_warning_subtitle, violationCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = onPasswordChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_password_input"),
                    label = { Text(stringResource(R.string.exam_exit_password_label)) },
                    placeholder = { Text(stringResource(R.string.exam_exit_password_placeholder)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                    ),
                    singleLine = true,
                    isError = isPasswordError,
                    supportingText = if (isPasswordError) {
                        {
                            Text(
                                text = stringResource(R.string.exam_exit_password_error),
                                color = colorScheme.error,
                                modifier = Modifier.testTag("alarm_password_error"),
                            )
                        }
                    } else {
                        null
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(R.string.exam_show_password_cd),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onConfirmSilenceAlarm() },
                    ),
                    shape = MaterialTheme.shapes.medium,
                )

                Button(
                    onClick = onConfirmSilenceAlarm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("silence_alarm_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.error,
                        contentColor = colorScheme.onError,
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.exam_cheat_silence_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = onConfirmExitFromAlarm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cheat_exit_button"),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.exam_cheat_exit_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExamWebView(
    url: String,
    onWebViewCreated: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onPageStarted: () -> Unit,
    onPageFinished: () -> Unit,
    onPageError: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )

                settings.apply {
                    // Required ExamBrowser WebView settings
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    if (!userAgentString.contains("ExamBrowserMasBaim")) {
                        userAgentString = "$userAgentString ExamBrowserMasBaim"
                    }

                    // Helpful viewport & layout behavior for exam portals
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false

                    // Security hardening: prevent local file/content access and pop-out windows
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase()
                        // Allow only http/https navigation inside the WebView; block external schemes
                        return scheme != "http" && scheme != "https"
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        onPageStarted()
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onPageFinished()
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            onPageError(error?.description?.toString())
                        }
                    }
                }

                onWebViewCreated(this)
                loadUrl(url)
            }
        },
        update = { webView ->
            if (webView.url == null) {
                webView.loadUrl(url)
            }
        },
    )
}

@Composable
private fun ExamErrorOverlay(
    errorDetail: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .background(colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.errorContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = colorScheme.error,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.exam_error_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.exam_error_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!errorDetail.isNullOrBlank()) {
                Text(
                    text = errorDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier.testTag("exam_retry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.exam_retry_button))
            }
        }
    }
}

@Composable
private fun ExitExamPasswordDialog(
    passwordInput: String,
    isError: Boolean,
    onPasswordChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = true,
        ),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.exam_exit_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.exam_exit_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = onPasswordChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exit_password_input"),
                    label = { Text(stringResource(R.string.exam_exit_password_label)) },
                    placeholder = { Text(stringResource(R.string.exam_exit_password_placeholder)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                    ),
                    singleLine = true,
                    isError = isError,
                    supportingText = if (isError) {
                        {
                            Text(
                                text = stringResource(R.string.exam_exit_password_error),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("exit_password_error"),
                            )
                        }
                    } else {
                        null
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(R.string.exam_show_password_cd),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onConfirm() },
                    ),
                    shape = MaterialTheme.shapes.medium,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("exit_cancel_button"),
            ) {
                Text(stringResource(R.string.exam_exit_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("exit_confirm_button"),
            ) {
                Text(stringResource(R.string.exam_exit_confirm))
            }
        },
    )
}

private fun enableImmersiveMode(activity: Activity, view: View) {
    val window = activity.window
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
    WindowInsetsControllerCompat(window, view).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}

private fun disableImmersiveMode(activity: Activity, view: View) {
    val window = activity.window
    WindowInsetsControllerCompat(window, view).show(WindowInsetsCompat.Type.systemBars())
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
