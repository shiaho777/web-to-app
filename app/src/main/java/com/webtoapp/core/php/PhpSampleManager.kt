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
                icon = "book",
                tags = listOf("PHP 8", "Markdown", Strings.sampleTagSqlite)
            ),
            TypedSampleProject(
                id = "php-slim$suffix",
                name = Strings.samplePhpSlimName,
                description = Strings.samplePhpSlimDesc,
                frameworkName = "PHP",
                icon = "warning",
                tags = listOf("PHP 8", Strings.sampleTagRest, Strings.sampleTagSqlite)
            ),
            TypedSampleProject(
                id = "php-vanilla$suffix",
                name = Strings.samplePhpVanillaName,
                description = Strings.samplePhpVanillaDesc,
                frameworkName = "PHP",
                icon = "key",
                tags = listOf("PHP 8", Strings.sampleTagNoFramework)
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
