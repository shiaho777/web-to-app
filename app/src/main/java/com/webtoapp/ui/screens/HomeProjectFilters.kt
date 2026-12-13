package com.webtoapp.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.home.*

internal fun ProjectFeature.presentation() = when (this) {
    ProjectFeature.ACTIVATION -> Icons.Outlined.Key to Strings.activationCodeVerify
    ProjectFeature.AD_BLOCK -> Icons.Outlined.Block to Strings.adBlocking
    ProjectFeature.ANNOUNCEMENT -> Icons.Outlined.Info to Strings.popupAnnouncement
}
