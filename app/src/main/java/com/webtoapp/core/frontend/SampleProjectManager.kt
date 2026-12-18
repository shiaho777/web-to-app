package com.webtoapp.core.frontend

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import java.io.File

object SampleProjectManager {

    fun getSampleProjects(): List<SampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            SampleProject(
                id = "vue-demo$suffix",
                name = Strings.sampleVueCounterName,
                description = Strings.sampleVueCounterDesc,
                framework = FrontendFramework.VUE,
                icon = "🟢",
                tags = listOf("Vue 3", Strings.sampleVueCounterTagReactive)
            ),
            SampleProject(
                id = "react-demo$suffix",
                name = Strings.sampleReactTodoName,
                description = Strings.sampleReactTodoDesc,
                framework = FrontendFramework.REACT,
                icon = "⚛️",
                tags = listOf("React 18", "Hooks")
            ),
            SampleProject(
                id = "vite-vanilla$suffix",
                name = Strings.sampleWeatherAppName,
                description = Strings.sampleWeatherAppDesc,
                framework = FrontendFramework.VITE,
                icon = "🌤️",
                tags = listOf("Vite", "Vanilla JS")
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

data class SampleProject(
    val id: String,
    val name: String,
    val description: String,
    val framework: FrontendFramework,
    val icon: String,
    val tags: List<String>
)
