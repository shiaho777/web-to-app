package com.webtoapp.core.announcement

import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.AnnouncementTemplateType
import com.webtoapp.data.model.WebApp

internal val WebApp.enabledAnnouncement: Announcement?
    get() = announcement?.takeIf { announcementEnabled && it.enabled }

internal fun ShellConfig.toAnnouncement(): Announcement = Announcement(
    enabled = announcementEnabled,
    title = announcementTitle,
    content = announcementContent,
    contentIsHtml = announcementContentIsHtml,
    linkUrl = announcementLink.ifBlank { null },
    linkText = announcementLinkText.ifBlank { null },
    showOnce = announcementShowOnce,
    version = announcementVersion,
    template = AnnouncementTemplateType.entries.firstOrNull { it.name == announcementTemplate }
        ?: AnnouncementTemplateType.MINIMAL,
    requireConfirmation = announcementRequireConfirmation,
    allowNeverShow = announcementAllowNeverShow,
    triggerOnLaunch = announcementTriggerOnLaunch,
    triggerOnNoNetwork = announcementTriggerOnNoNetwork,
    triggerIntervalMinutes = announcementTriggerIntervalMinutes,
    triggerIntervalIncludeLaunch = announcementTriggerIntervalIncludeLaunch,
    showIcon = announcementShowIcon
)
