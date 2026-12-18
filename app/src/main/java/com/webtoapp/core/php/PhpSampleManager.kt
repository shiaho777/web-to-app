package com.webtoapp.core.php

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject

object PhpSampleManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "php-laravel$suffix",
                name = Strings.samplePhpLaravelName,
                description = Strings.samplePhpLaravelDesc,
                frameworkName = "PHP",
                icon = "edit",
                tags = listOf("PHP 8", "Markdown", Strings.sampleTagSqlite),
                brandColor = 0xFF925A43
            ),
            TypedSampleProject(
                id = "php-slim$suffix",
                name = Strings.samplePhpSlimName,
                description = Strings.samplePhpSlimDesc,
                frameworkName = "PHP",
                icon = "check",
                tags = listOf("PHP 8", Strings.sampleTagRest, Strings.sampleTagSqlite),
                brandColor = 0xFF496451
            ),
            TypedSampleProject(
                id = "php-vanilla$suffix",
                name = Strings.samplePhpVanillaName,
                description = Strings.samplePhpVanillaDesc,
                frameworkName = "PHP",
                icon = "php",
                tags = listOf("PHP 8", Strings.sampleTagNoFramework),
                brandColor = 0xFF777BB4
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
