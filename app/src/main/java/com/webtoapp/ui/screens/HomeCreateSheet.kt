package com.webtoapp.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CreateAppSheet(
    advanced: Boolean,
    onDismiss: () -> Unit,
    onOpenRuntimeDeps: () -> Unit,
    onSelect: (CreateRoute) -> Unit
) {
    val catalog = remember(advanced, Strings.lang) { HomeCreateCatalog(advanced) }
    val context = LocalContext.current.applicationContext
    val runtimes by produceState<CreateRuntimeStatus?>(null, advanced, context) {
        if (advanced) {
            value = withContext(Dispatchers.IO) {
                CreateRuntimeStatus(
                    NodeDependencyManager.getDeviceAbi(),
                    RuntimeKind.entries.filterTo(mutableSetOf()) { it.ready(context) }
                )
            }
        }
    }
    val pager = rememberPagerState { 2 }
    var searching by rememberSaveable { mutableStateOf(false) }
    HostModalSheet(onDismiss) { closeWith ->
        val focus = LocalFocusManager.current
        fun open(action: () -> Unit) {
            focus.clearFocus()
            closeWith {
                onDismiss()
                action()
            }
        }
        val choose: (CreateRoute) -> Unit = { route -> open { onSelect(route) } }
        val inset = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)
        Column(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(searching)) {
            if (searching) {
                CreateSearch(catalog, choose, runtimes, onBack = { searching = false })
            } else {
                Row(inset, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Strings.createApp,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    ToolIconButton({ searching = true }, Icons.Outlined.Search, Strings.createFindType)
                    ToolIconButton({ closeWith(onDismiss) }, Icons.Outlined.Close, Strings.close)
                }
                val list = Modifier.fillMaxWidth().weight(1f, fill = false)
                if (advanced) {
                    val (servers, common) = remember(catalog) {
                        catalog.routes.partition { it.group == CreateGroup.Server }
                    }
                    WtaTabRow(
                        listOf(WtaTab(Strings.createSitesFiles, common.size), WtaTab(Strings.createServerProjects, servers.size)),
                        pager, inset.padding(vertical = WtaSpacing.Small)
                    )
                    HorizontalPager(
                        state = pager,
                        modifier = list,
                        beyondViewportPageCount = 1,
                        verticalAlignment = Alignment.Top,
                        flingBehavior = PagerDefaults.flingBehavior(
                            pager, snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                        )
                    ) { page ->
                        if (page == 0) {
                            CreateGroups(common, choose)
                        } else {
                            CreateGroups(servers, choose, runtimes = runtimes, onRuntime = { open(onOpenRuntimeDeps) })
                        }
                    }
                } else {
                    CreateGroups(catalog.routes, choose, list)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CreateSearch(
    catalog: HomeCreateCatalog,
    choose: (CreateRoute) -> Unit,
    runtimes: CreateRuntimeStatus?,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, catalog) { catalog.search(query) }
    val request = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    BackHandler(onBack = onBack)
    Row(
        Modifier.fillMaxWidth().padding(start = WtaSpacing.Small, end = WtaSpacing.ScreenHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
    ) {
        ToolIconButton(onBack, Icons.AutoMirrored.Outlined.ArrowBack, Strings.back)
        WtaTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = Strings.createFindType,
            modifier = Modifier.weight(1f).focusRequester(request),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (matches.size == 1) choose(matches.single()) else focus.clearFocus()
            }),
            trailingIcon = {
                if (query.isNotEmpty()) {
                    ToolIconButton({ query = ""; request.requestFocus() }, Icons.Outlined.Close, Strings.clear)
                }
            }
        )
    }
    LaunchedEffect(request) { request.requestFocus() }
    CreateGroups(matches, choose, Modifier.weight(1f), runtimes)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateGroups(
    routes: List<CreateRoute>,
    choose: (CreateRoute) -> Unit,
    modifier: Modifier = Modifier,
    runtimes: CreateRuntimeStatus? = null,
    onRuntime: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(routes) { scroll.scrollTo(0) }
    Column(
        modifier.fillMaxWidth().verticalScroll(scroll)
            .padding(horizontal = WtaSpacing.ScreenHorizontal)
            .padding(top = WtaSpacing.Small, bottom = WtaSpacing.ExtraLarge),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
    ) {
        if (routes.isEmpty()) {
            Text(
                Strings.noSearchResult,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = WtaSpacing.ExtraLarge)
            )
        }
        routes.groupBy { it.group }.forEach { (group, items) ->
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                if (onRuntime == null) {
                    Text(
                        group.heading(),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier.padding(start = WtaSpacing.Tiny).semantics { heading() }
                    )
                }
                WtaSettingCard {
                    items.forEach { route ->
                        WtaSettingRow(
                            title = route.title(),
                            titleStyle = MaterialTheme.typography.titleSmallEmphasized,
                            subtitle = route.subtitle(runtimes),
                            showIconPlate = false,
                            iconContent = {
                                if (route == CreateRoute.Widget) {
                                    ToolGlyph(Icons.Outlined.Widgets)
                                } else {
                                    HomeTypeIcon(route.type, Modifier.size(WtaSize.IconPlate), Modifier.size(WtaSize.Icon))
                                }
                            },
                            onClick = rememberHapticClick { choose(route) }
                        ) { CreateChevron() }
                    }
                }
            }
        }
        if (onRuntime != null) {
            WtaSettingCard {
                WtaSettingRow(
                    title = Strings.menuRuntimeDeps,
                    subtitle = Strings.runtimeDepsSubtitle.ifDescriptionsShown(),
                    icon = Icons.Outlined.Memory,
                    onClick = rememberHapticClick(onRuntime)
                ) { CreateChevron() }
            }
        }
    }
}

@Composable
private fun CreateRoute.subtitle(runtimes: CreateRuntimeStatus?): String? {
    val detail = description().ifDescriptionsShown()
    val kind = runtime ?: return detail
    val version = "${Strings.runtimeTargetVersion} ${kind.version}"
    val status = runtimes?.let { "$version · ${it.status(kind)}" } ?: version
    return if (detail == null) status else "$status\n$detail"
}

@Composable
private fun CreateChevron() {
    Icon(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(WtaSize.Icon)
    )
}
