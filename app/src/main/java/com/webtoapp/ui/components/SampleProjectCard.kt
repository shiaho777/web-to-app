package com.webtoapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.frontend.SampleProjectManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.TypedSampleProject

@Composable
fun SampleProjectsCard(
    onSelectSample: (TypedSampleProject) -> Unit,
    modifier: Modifier = Modifier
) {
    TypedSampleProjectsCard(
        title = Strings.sampleProjects,
        subtitle = Strings.quickExperienceFrontend,
        samples = SampleProjectManager.getSampleProjects(),
        onSelectSample = onSelectSample,
        modifier = modifier
    )
}
