package com.webtoapp.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webtoapp.core.activation.ActivationResult
import com.webtoapp.core.activation.ActivationCodeType
import com.webtoapp.core.activation.ActivationStatus
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.optionSurface
import com.webtoapp.ui.design.WtaAlertDialog
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.webtoapp.ui.design.LocalTonalControls
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.util.threadLocalCompat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun EnhancedActivationDialog(
    onDismiss: () -> Unit,
    onActivate: (suspend (String) -> ActivationResult)?,
    activationStatus: ActivationStatus? = null,
    customTitle: String = "",
    customSubtitle: String = "",
    customInputLabel: String = "",
    customButtonText: String = ""
) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var activationResult by remember { mutableStateOf<ActivationResult?>(null) }

    val submit = {
        if (!isLoading) {
            when {
                onActivate == null -> onDismiss()
                code.isBlank() -> error = Strings.pleaseEnterActivationCode
                else -> {
                    error = null
                    activationResult = null
                    isLoading = true
                }
            }
        }
    }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                ActivationDialogHeader(
                    title = customTitle.ifBlank { Strings.activateApp },
                    subtitle = customSubtitle.ifBlank { Strings.enterActivationCodeToContinue },
                    isLoading = isLoading,
                    result = activationResult
                )

                activationStatus?.let { status ->
                    if (status.isActivated) {
                        EnhancedActivationStatusCard(status = status)
                    }
                }

                AnimatedVisibility(
                    visible = activationResult !is ActivationResult.Success &&
                        activationResult !is ActivationResult.AlreadyActivated,
                    enter = WtaExpandIn,
                    exit = WtaShrinkOut
                ) {
                    CompositionLocalProvider(LocalTonalControls provides true) {
                        WtaTextField(
                            value = code,
                            onValueChange = {
                                code = it.filter { c -> c.isLetterOrDigit() }
                                    .take(com.webtoapp.core.activation.ActivationManager.MAX_CODE_LENGTH)
                                error = null
                                activationResult = null
                            },
                            label = { Text(customInputLabel.ifBlank { Strings.inputActivationCode }) },
                            placeholder = { Text(Strings.activationCodeExample) },
                            singleLine = true,
                            isError = error != null || activationResult?.let { it !is ActivationResult.Empty } == true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            supportingText = error?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isLoading,
                            readOnly = onActivate == null,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = 1.sp
                            )
                        )
                    }
                }

                activationResult?.takeUnless { it is ActivationResult.Success || it is ActivationResult.AlreadyActivated }?.let { result ->
                    ActivationResultCard(result = result)
                }
            }
        },
        confirmButton = {
            AnimatedVisibility(
                visible = activationResult !is ActivationResult.Success &&
                    activationResult !is ActivationResult.AlreadyActivated,
                enter = WtaFadeIn,
                exit = WtaFadeOut
            ) {
                Button(
                    onClick = submit,
                    enabled = !isLoading && (onActivate == null || code.isNotBlank())
                ) {
                    Text(
                        customButtonText.ifBlank { Strings.activate },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )

    LaunchedEffect(isLoading) {
        if (isLoading && code.isNotBlank() && onActivate != null) {
            val result = onActivate(code)
            activationResult = result
            isLoading = false

            if (result is ActivationResult.Success ||
                result is ActivationResult.AlreadyActivated
            ) {
                kotlinx.coroutines.delay(1500)
                onDismiss()
            }
        }
    }
}

@Composable
private fun ActivationDialogHeader(
    title: String,
    subtitle: String,
    isLoading: Boolean,
    result: ActivationResult?
) {
    val colors = MaterialTheme.colorScheme
    val failed = result is ActivationResult.Invalid || result is ActivationResult.Expired ||
        result is ActivationResult.UsageExceeded

    val icon: ImageVector = when (result) {
        is ActivationResult.Success -> Icons.Filled.CheckCircle
        is ActivationResult.Invalid -> Icons.Filled.Cancel
        is ActivationResult.Expired -> Icons.Filled.TimerOff
        is ActivationResult.UsageExceeded -> Icons.Filled.Block
        is ActivationResult.AlreadyActivated -> Icons.Filled.Verified
        else -> Icons.Outlined.Key
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (failed) colors.errorContainer else colors.primaryContainer,
            contentColor = if (failed) colors.onErrorContainer else colors.onPrimaryContainer
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (isLoading) WtaLoadingIndicator(size = 24.dp, color = LocalContentColor.current)
                else Icon(icon, null, Modifier.size(26.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when (result) {
                    is ActivationResult.Success -> Strings.activationSuccess
                    is ActivationResult.AlreadyActivated -> Strings.appAlreadyActivated
                    else -> title
                },
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                when (result) {
                    is ActivationResult.Success -> Strings.activationSuccessHint
                    is ActivationResult.AlreadyActivated -> Strings.appAlreadyActivatedHint
                    else -> subtitle
                },
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActivationResultCard(result: ActivationResult) {
    val tones = MaterialTheme.colorScheme
    val (icon, title, message, containerColor, contentColor, suggestion) = when (result) {
        is ActivationResult.Success -> ResultCardData(
            icon = Icons.Filled.CheckCircle,
            title = Strings.activationSuccess,
            message = Strings.activationSuccessDetail,
            containerColor = tones.primaryContainer,
            contentColor = tones.onPrimaryContainer,
            suggestion = null
        )
        is ActivationResult.Invalid -> ResultCardData(
            icon = Icons.Filled.Cancel,
            title = Strings.invalidActivationCode,
            message = result.message.ifBlank { Strings.invalidActivationCode },
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.error,
            suggestion = Strings.invalidCodeSuggestion
        )
        is ActivationResult.Expired -> ResultCardData(
            icon = Icons.Filled.TimerOff,
            title = Strings.activationCodeExpired,
            message = Strings.expiredDetail,
            containerColor = tones.errorContainer,
            contentColor = tones.onErrorContainer,
            suggestion = Strings.expiredSuggestion
        )
        is ActivationResult.UsageExceeded -> ResultCardData(
            icon = Icons.Filled.Block,
            title = Strings.activationCodeUsageExceeded,
            message = Strings.usageExceededDetail,
            containerColor = tones.errorContainer,
            contentColor = tones.onErrorContainer,
            suggestion = Strings.usageExceededSuggestion
        )
        is ActivationResult.AlreadyActivated -> ResultCardData(
            icon = Icons.Filled.Verified,
            title = Strings.appAlreadyActivated,
            message = Strings.alreadyActivatedDetail,
            containerColor = MaterialTheme.colorScheme.optionSurface,
            contentColor = MaterialTheme.colorScheme.primary,
            suggestion = null
        )
        is ActivationResult.Empty -> return
    }

    AnimatedVisibility(
        visible = true,
        enter = WtaExpandIn
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                }

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                    lineHeight = 18.sp
                )

                suggestion?.let { sug ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = sug,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.7f),
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun EnhancedActivationStatusCard(status: ActivationStatus) {
    val isValid = status.isValid
    val tones = MaterialTheme.colorScheme
    val primaryColor = when {
        isValid -> tones.onPrimaryContainer
        else -> MaterialTheme.colorScheme.error
    }
    val bgColor = when {
        isValid -> tones.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isValid) Icons.Filled.Sync else Icons.Filled.GppBad,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isValid) Strings.activationNeedsReverify else Strings.activationExpired,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor
                    )
                }

                status.codeType?.let { type ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = primaryColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = getStatusTypeName(type),
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            status.activatedTime?.let { time ->
                StatusInfoRow(
                    icon = Icons.Outlined.CalendarMonth,
                    label = Strings.activationTime,
                    value = formatTime(time),
                    color = primaryColor
                )
            }

            status.expireTime?.let {
                val remaining = status.remainingTimeMs
                if (remaining != null && remaining > 0) {
                    val days = remaining / (24 * 60 * 60 * 1000)
                    val hours = (remaining % (24 * 60 * 60 * 1000)) / (60 * 60 * 1000)
                    StatusInfoRow(
                        icon = Icons.Outlined.Timer,
                        label = Strings.remainingTime,
                        value = "${days}${Strings.days} ${hours}${Strings.hours}",
                        color = primaryColor
                    )

                    status.activatedTime?.let { activatedTime ->
                        val totalDuration = it - activatedTime
                        if (totalDuration > 0) {
                            val elapsed = System.currentTimeMillis() - activatedTime
                            val progress = (elapsed.toFloat() / totalDuration).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { 1f - progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (progress > 0.8f) tones.error else primaryColor,
                                trackColor = primaryColor.copy(alpha = 0.1f),
                                gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                            )
                        }
                    }
                } else {
                    StatusInfoRow(
                        icon = Icons.Outlined.EventBusy,
                        label = Strings.expireTime,
                        value = formatTime(it),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            status.usageLimit?.let { limit ->
                val remaining = status.remainingUsage ?: 0
                StatusInfoRow(
                    icon = Icons.Outlined.ConfirmationNumber,
                    label = Strings.remainingUsage,
                    value = "$remaining / $limit",
                    color = primaryColor
                )
                val progress = if (limit > 0) status.usageCount.toFloat() / limit else 0f
                LinearProgressIndicator(
                    progress = { 1f - progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (progress > 0.8f) tones.error else primaryColor,
                    trackColor = primaryColor.copy(alpha = 0.1f),
                    gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                )
            }

            status.deviceId?.let {
                StatusInfoRow(
                    icon = Icons.Outlined.PhonelinkLock,
                    label = Strings.deviceBound,
                    value = "",
                    color = primaryColor
                )
            }
        }
    }
}

@Composable
private fun StatusInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = color.copy(alpha = 0.6f),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = 0.7f)
        )
        if (value.isNotBlank()) {
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}

private data class ResultCardData(
    val icon: ImageVector,
    val title: String,
    val message: String,
    val containerColor: Color,
    val contentColor: Color,
    val suggestion: String?
)

private fun getStatusTypeName(type: ActivationCodeType): String = when (type) {
    ActivationCodeType.PERMANENT -> Strings.activationTypePermanent
    ActivationCodeType.TIME_LIMITED -> Strings.activationTypeTimeLimited
    ActivationCodeType.USAGE_LIMITED -> Strings.activationTypeUsageLimited
    ActivationCodeType.COMBINED -> Strings.activationTypeCombined
}

private val ACTIVATION_DATE_FORMAT = threadLocalCompat {
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
}

private fun formatTime(timestamp: Long): String {
    return ACTIVATION_DATE_FORMAT.get()!!.format(Date(timestamp))
}
