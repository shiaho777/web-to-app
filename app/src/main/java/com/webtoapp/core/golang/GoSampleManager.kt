package com.webtoapp.core.golang

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject

object GoSampleManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "go-gin$suffix",
                name = Strings.sampleGoGinName,
                description = Strings.sampleGoGinDesc,
                frameworkName = "Gin",
                icon = "folder",
                tags = listOf("Gin", "ZIP", "APK")
            ),
            TypedSampleProject(
                id = "go-fiber$suffix",
                name = Strings.sampleGoFiberName,
                description = Strings.sampleGoFiberDesc,
                frameworkName = "Fiber",
                icon = "analytics",
                tags = listOf("Fiber 2", Strings.sampleTagHighPerf)
            ),
            TypedSampleProject(
                id = "go-echo$suffix",
                name = Strings.sampleGoEchoName,
                description = Strings.sampleGoEchoDesc,
                frameworkName = "Echo",
                icon = "antenna",
                tags = listOf("Echo 4", Strings.sampleTagMinimalApi)
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
