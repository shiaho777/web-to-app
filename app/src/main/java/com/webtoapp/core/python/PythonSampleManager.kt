package com.webtoapp.core.python

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject

object PythonSampleManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "python-flask$suffix",
                name = Strings.samplePythonFlaskName,
                description = Strings.samplePythonFlaskDesc,
                frameworkName = "Flask",
                icon = "search",
                tags = listOf("Flask 3", Strings.sampleTagWsgi, "JSON")
            ),
            TypedSampleProject(
                id = "python-fastapi$suffix",
                name = Strings.samplePythonFastapiName,
                description = Strings.samplePythonFastapiDesc,
                frameworkName = "FastAPI",
                icon = "link",
                tags = listOf("FastAPI", Strings.sampleTagAsgi, Strings.sampleTagOpenapi)
            ),
            TypedSampleProject(
                id = "python-django$suffix",
                name = Strings.samplePythonDjangoName,
                description = Strings.samplePythonDjangoDesc,
                frameworkName = "Django",
                icon = "edit_note",
                tags = listOf("Django 5", Strings.sampleTagOrm, Strings.sampleTagSqlite)
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
