package com.sambal.attendancetracker.presentation.notifications

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_PADDING = 24.dp
private val TEXT_GAP = 12.dp
private val BUTTON_GAP = 12.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0

const val TEST_TAG_NOTIFICATION_ALLOW_BUTTON = "notification_permission_allow"
const val TEST_TAG_NOTIFICATION_NOT_NOW_BUTTON = "notification_permission_not_now"

@Composable
fun NotificationPermissionRoute(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationPermissionViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val hasPromptedBefore by viewModel.hasPromptedBefore.collectAsStateWithLifecycle()

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) {
            viewModel.onPermissionStateChanged()
            onFinished()
        }

    LifecycleResumeEffect(context, viewModel) {
        if (areAppNotificationsEnabled(context)) {
            viewModel.onPermissionStateChanged()
        }
        onPauseOrDispose {}
    }

    NotificationPermissionScreen(
        onAllow = {
            if (areAppNotificationsEnabled(context)) {
                viewModel.onPermissionStateChanged()
                onFinished()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val activity = context.findActivity()
                val canShowSystemDialog =
                    !hasPromptedBefore ||
                        (
                            activity != null &&
                                ActivityCompat.shouldShowRequestPermissionRationale(
                                    activity,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                )
                        )
                if (canShowSystemDialog) {
                    viewModel.onSystemPromptLaunched()
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            } else {
                openAppNotificationSettings(context)
            }
        },
        onNotNow = onFinished,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationPermissionScreen(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.notification_permission_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(SCREEN_PADDING),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.notification_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(TEXT_GAP))
            Text(
                text = stringResource(R.string.notification_permission_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SCREEN_PADDING))
            Button(
                onClick = onAllow,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_NOTIFICATION_ALLOW_BUTTON),
            ) {
                Text(text = stringResource(R.string.notification_permission_allow))
            }
            Spacer(modifier = Modifier.height(BUTTON_GAP))
            OutlinedButton(
                onClick = onNotNow,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_NOTIFICATION_NOT_NOW_BUTTON),
            ) {
                Text(text = stringResource(R.string.notification_permission_not_now))
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationPermissionScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            NotificationPermissionScreen(
                onAllow = {},
                onNotNow = {},
            )
        }
    }
}
