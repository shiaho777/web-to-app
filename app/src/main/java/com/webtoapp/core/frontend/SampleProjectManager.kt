package com.webtoapp.core.frontend

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject
import java.io.File

object SampleProjectManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "vue-demo$suffix",
                name = Strings.sampleVueHtmlName,
                description = Strings.sampleVueHtmlDesc,
                frameworkName = "Vue 3",
                icon = "code",
                tags = listOf("Vue 3", "HTML", "CSS")
            ),
            TypedSampleProject(
                id = "react-demo$suffix",
                name = Strings.sampleReactIconName,
                description = Strings.sampleReactIconDesc,
                frameworkName = "React 18",
                icon = "image",
                tags = listOf("React 18", "PNG")
            ),
            TypedSampleProject(
                id = "vite-vanilla$suffix",
                name = Strings.sampleViteJsonName,
                description = Strings.sampleViteJsonDesc,
                frameworkName = "Vite",
                icon = "file",
                tags = listOf("Vite", "JSON")
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String,
        forceRefresh: Boolean = false
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId, forceRefresh)

    suspend fun getSampleDistPath(
        context: Context,
        projectId: String
    ): Result<String> {
        val extractResult = extractSampleProject(context, projectId)
        return extractResult.map { projectPath ->
            "$projectPath/dist"
        }
    }

    fun clearExtractedProjects(context: Context) {
        val samplesDir = File(context.filesDir, "sample_projects")
        if (samplesDir.exists()) {
            samplesDir.deleteRecursively()
        }
    }
}
