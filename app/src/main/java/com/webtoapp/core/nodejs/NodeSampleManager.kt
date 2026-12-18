package com.webtoapp.core.nodejs

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject

object NodeSampleManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "nodejs-express$suffix",
                name = Strings.sampleNodeExpressName,
                description = Strings.sampleNodeExpressDesc,
                frameworkName = "Node.js",
                icon = "check_circle",
                tags = listOf("Node.js", "JSON", "CRUD"),
                brandColor = 0xFF259D3D
            ),
            TypedSampleProject(
                id = "nodejs-fastify$suffix",
                name = Strings.sampleNodeFastifyName,
                description = Strings.sampleNodeFastifyDesc,
                frameworkName = "Node.js",
                icon = "analytics",
                tags = listOf("Node.js", "CPU", "RSS"),
                brandColor = 0xFF000000
            ),
            TypedSampleProject(
                id = "nodejs-koa$suffix",
                name = Strings.sampleNodeKoaName,
                description = Strings.sampleNodeKoaDesc,
                frameworkName = "Node.js",
                icon = "edit_note",
                tags = listOf("Node.js", "Markdown", "JSON"),
                brandColor = 0xFF33333D
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
