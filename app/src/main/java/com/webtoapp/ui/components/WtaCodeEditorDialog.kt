package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowLeft
import androidx.compose.material.icons.automirrored.rounded.ArrowRight
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaDivider
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaInfoChip
import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaIconPlate
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import kotlinx.coroutines.launch

class CodeEditorDraft(initialContent: String) {
    internal val value = mutableStateOf(TextFieldValue(initialContent, TextRange(initialContent.length)))
    internal val showSearch = mutableStateOf(false)
    internal val showReplace = mutableStateOf(false)
    internal val query = mutableStateOf("")
    internal val replacement = mutableStateOf("")
    internal val matchCase = mutableStateOf(false)
    internal val activeIndex = mutableIntStateOf(0)
    internal val softWrap = mutableStateOf(true)
    internal val confirmDiscard = mutableStateOf(false)
    internal val horizontalOffset = mutableIntStateOf(0)
    internal val verticalOffset = mutableIntStateOf(0)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WtaCodeEditorDialog(
    language: String,
    initialContent: String,
    placeholder: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    canSaveEmpty: Boolean = false,
    draft: CodeEditorDraft = remember(initialContent) { CodeEditorDraft(initialContent) },
    saving: Boolean = false,
    notice: (@Composable () -> Unit)? = null,
) {
    var textFieldValue by draft.value
    val codeText = textFieldValue.text
    val isModified = codeText != initialContent
    val colors = MaterialTheme.colorScheme
    val scheme = rememberEditorColorScheme()
    val density = LocalDensity.current

    var showDiscardConfirm by draft.confirmDiscard
    var showSearch by draft.showSearch
    var showReplace by draft.showReplace
    var searchQuery by draft.query
    var replaceQuery by draft.replacement
    var matchCase by draft.matchCase
    var activeMatchIndex by draft.activeIndex
    val editorFocus = remember { FocusRequester() }
    val replaceFocus = remember { FocusRequester() }
    var editorFocused by remember { mutableStateOf(false) }
    var restoreEditorFocus by remember { mutableStateOf(false) }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val searchFocusRequester = remember { FocusRequester() }
    val verticalScrollState = rememberScrollState(remember(draft) { draft.verticalOffset.intValue })
    val horizontalScrollState = rememberScrollState(remember(draft) { draft.horizontalOffset.intValue })
    LaunchedEffect(draft, verticalScrollState, horizontalScrollState) {
        snapshotFlow { verticalScrollState.value to horizontalScrollState.value }.collect { (y, x) ->
            draft.verticalOffset.intValue = y
            draft.horizontalOffset.intValue = x
        }
    }
    var softWrap by draft.softWrap
    val syntax = remember(language, scheme) { CodeSyntaxTransformation(language, scheme) }
    val editorTextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        color = scheme.foreground
    )
    val searchFieldStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        color = colors.onSurface
    )

    val lineStarts = remember(codeText) {
        IntArray(codeText.count { it == '\n' } + 1).also { starts ->
            var line = 0
            codeText.forEachIndexed { index, char ->
                if (char == '\n') starts[++line] = index + 1
            }
        }
    }
    val lineCount = lineStarts.size
    val cursor = textFieldValue.selection.start
    val cursorLine = lineStarts.binarySearch(cursor).let { if (it >= 0) it else -it - 2 } + 1
    val showGutter = !softWrap
    val textInset = if (showGutter) 9.dp else 12.dp
    val gutterWidth = with(density) {
        maxOf(44.dp, (editorTextStyle.fontSize.toPx() * 0.65f * lineCount.toString().length).toDp() + 12.dp)
    }
    val matches = remember(showSearch, codeText, searchQuery, matchCase) {
        if (showSearch) findMatchRanges(codeText, searchQuery, matchCase) else emptyList()
    }
    val matchColor = colors.primary.copy(alpha = 0.22f)
    val activeMatchColor = colors.primary.copy(alpha = 0.45f)
    val transformation = remember(syntax, matches, activeMatchIndex, matchColor, activeMatchColor) {
        SearchHighlightTransformation(syntax, matches, activeMatchIndex, matchColor, activeMatchColor)
    }

    fun closeSearch() {
        showSearch = false
        showReplace = false
        if (restoreEditorFocus && !editorFocused) {
            val match = matches.getOrNull(activeMatchIndex)
            if (match != null && textFieldValue.composition == null) {
                textFieldValue = textFieldValue.copy(selection = match)
            }
            editorFocus.requestFocus()
        }
    }

    fun toggleSearch() {
        if (showSearch) {
            closeSearch()
        } else {
            restoreEditorFocus = editorFocused
            showSearch = true
        }
    }

    LaunchedEffect(matches) {
        activeMatchIndex = activeMatchIndex.coerceIn(0, matches.lastIndex.coerceAtLeast(0))
    }

    fun selectMatch(index: Int) {
        if (matches.isEmpty()) return
        val safeIndex = ((index % matches.size) + matches.size) % matches.size
        activeMatchIndex = safeIndex
        val range = matches[safeIndex]
        if (editorFocused) searchFocusRequester.requestFocus()
        textFieldValue = textFieldValue.copy(selection = range, composition = null)
    }

    fun goToNextMatch() {
        if (matches.isEmpty()) return
        selectMatch(activeMatchIndex + 1)
    }

    fun goToPreviousMatch() {
        if (matches.isEmpty()) return
        selectMatch(activeMatchIndex - 1)
    }

    fun replaceCurrent() {
        if (saving || matches.isEmpty() || searchQuery.isEmpty()) return
        val range = matches[activeMatchIndex.coerceIn(0, matches.lastIndex)]
        val nextText = codeText.replaceRange(range.start, range.end, replaceQuery)
        val nextCursor = range.start + replaceQuery.length
        textFieldValue = TextFieldValue(
            text = nextText,
            selection = TextRange(nextCursor, nextCursor)
        )
    }

    fun replaceAllMatches() {
        if (saving || searchQuery.isEmpty()) return
        val nextText = replaceAllMatches(codeText, searchQuery, replaceQuery, matchCase)
        textFieldValue = TextFieldValue(
            text = nextText,
            selection = TextRange(nextText.length)
        )
        activeMatchIndex = 0
    }

    val activeMatch = matches.getOrNull(activeMatchIndex)
    if (activeMatch != null && !editorFocused && textFieldValue.composition == null) {
        val motion = MaterialTheme.motionScheme
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val viewportHeight = verticalScrollState.viewportSize
        val viewportWidth = horizontalScrollState.viewportSize
        LaunchedEffect(activeMatch, textLayout, viewportHeight, viewportWidth, softWrap, rtl) {
            val layout = textLayout ?: return@LaunchedEffect
            if (layout.layoutInput.text.text != codeText || viewportHeight == 0) return@LaunchedEffect
            val first = layout.getBoundingBox(activeMatch.start)
            val last = layout.getBoundingBox(activeMatch.end - 1)
            val insetY = with(density) { 8.dp.toPx() }
            val insetX = with(density) { textInset.toPx() }
            val spec = motion.fastSpatialSpec<Float>()
            val y = verticalScrollState.targetForRange(first.top + insetY, last.bottom + insetY)
            if (y != null) launch { verticalScrollState.animateScrollTo(y, spec) }
            if (!softWrap && viewportWidth > 0) {
                val left = minOf(first.left, last.left)
                val right = maxOf(first.right, last.right)
                val x = horizontalScrollState.targetForRange(
                    insetX + if (rtl) layout.size.width - right else left,
                    insetX + if (rtl) layout.size.width - left else right
                )
                if (x != null) launch { horizontalScrollState.animateScrollTo(x, spec) }
            }
        }
    }

    val requestDismiss: () -> Unit = {
        when {
            saving -> Unit
            isModified -> showDiscardConfirm = true
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            when {
                showReplace -> showReplace = false
                showSearch -> closeSearch()
                else -> requestDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !saving,
            dismissOnClickOutside = !saving
        )
    ) {
        com.webtoapp.ui.design.LocalDialogBackdrop.current?.invoke()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
            shape = RectangleShape
        ) {
            Column(modifier = Modifier.fillMaxSize().imePadding()) {
                Surface(color = colors.surfaceContainerLow) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Tiny),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WtaIconButton(
                            onClick = requestDismiss,
                            enabled = !saving,
                            icon = Icons.Rounded.Close,
                            contentDescription = Strings.close
                        )
                        WtaIconPlate(
                            containerColor = colors.primaryContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = colors.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(WtaSpacing.Small))
                        Text(
                            text = Strings.codeEditorTitle,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        AnimatedVisibility(
                            visible = isModified,
                            enter = WtaPopIn,
                            exit = WtaPopOut
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(end = WtaSpacing.Tiny)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary)
                            )
                        }
                        WtaIconButton(
                            onClick = { softWrap = !softWrap },
                            icon = Icons.AutoMirrored.Rounded.WrapText,
                            contentDescription = Strings.codeEditorSoftWrap,
                            tonal = softWrap
                        )
                        WtaIconButton(
                            onClick = { toggleSearch() },
                            icon = Icons.Rounded.Search,
                            contentDescription = Strings.codeEditorFind,
                            tonal = showSearch
                        )
                        val canSave = canSaveEmpty || codeText.isNotBlank()
                        WtaButton(
                            onClick = { onSave(codeText) },
                            text = if (saving) Strings.saving else Strings.saveFile,
                            variant = WtaButtonVariant.Primary,
                            size = WtaButtonSize.Small,
                            enabled = canSave && !saving,
                            leadingIcon = Icons.Rounded.Save,
                            modifier = Modifier
                                .padding(start = WtaSpacing.Tiny)
                                .animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())
                        )
                    }
                }
                WtaDivider()
                notice?.invoke()

                AnimatedVisibility(
                    visible = showSearch,
                    enter = WtaExpandIn,
                    exit = WtaShrinkOut
                ) {
                    LaunchedEffect(showSearch, showReplace) {
                        if (showSearch && !showReplace) searchFocusRequester.requestFocus()
                    }
                    Surface(color = colors.surfaceContainer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                WtaTextField(
                                    label = null,
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        activeMatchIndex = 0
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(searchFocusRequester),
                                    singleLine = true,
                                    textStyle = searchFieldStyle,
                                    placeholder = {
                                        Text(
                                            Strings.codeEditorFindHint,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(WtaSize.IconSmall)
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = { goToNextMatch() }
                                    ),
                                    shape = RoundedCornerShape(WtaRadius.Control)
                                )
                                Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                                WtaInfoChip(
                                    label = if (matches.isEmpty()) {
                                        "0/0"
                                    } else {
                                        "${activeMatchIndex + 1}/${matches.size}"
                                    },
                                    emphasized = true
                                )
                                WtaIconButton(
                                    onClick = { goToPreviousMatch() },
                                    icon = Icons.AutoMirrored.Rounded.ArrowLeft,
                                    contentDescription = Strings.codeEditorFindPrev,
                                    enabled = !saving && matches.isNotEmpty()
                                )
                                WtaIconButton(
                                    onClick = { goToNextMatch() },
                                    icon = Icons.AutoMirrored.Rounded.ArrowRight,
                                    contentDescription = Strings.codeEditorFindNext,
                                    enabled = !saving && matches.isNotEmpty()
                                )
                                WtaIconButton(
                                    onClick = { showReplace = !showReplace },
                                    icon = Icons.Rounded.FindReplace,
                                    contentDescription = Strings.codeEditorReplace,
                                    tonal = showReplace
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = WtaSpacing.Small),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                WtaChip(
                                    selected = matchCase,
                                    onClick = {
                                        matchCase = !matchCase
                                        activeMatchIndex = 0
                                    },
                                    label = Strings.codeEditorMatchCase,
                                    showSelectedCheck = false
                                )
                                if (searchQuery.isNotBlank() && matches.isEmpty()) {
                                    Text(
                                        Strings.codeEditorNoMatches,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.error
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = showReplace,
                                enter = WtaExpandIn,
                                exit = WtaShrinkOut
                            ) {
                                LaunchedEffect(showReplace) {
                                    if (showReplace) replaceFocus.requestFocus()
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = WtaSpacing.Small),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    WtaTextField(
                                        label = null,
                                        value = replaceQuery,
                                        onValueChange = { replaceQuery = it },
                                        modifier = Modifier.weight(1f).focusRequester(replaceFocus),
                                        singleLine = true,
                                        textStyle = searchFieldStyle,
                                        placeholder = {
                                            Text(
                                                Strings.codeEditorReplaceHint,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.FindReplace,
                                                contentDescription = null,
                                                modifier = Modifier.size(WtaSize.IconSmall)
                                            )
                                        },
                                        shape = RoundedCornerShape(WtaRadius.Control)
                                    )
                                    Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                                    WtaButton(
                                        onClick = { replaceCurrent() },
                                        text = Strings.codeEditorReplace,
                                        variant = WtaButtonVariant.Tonal,
                                        size = WtaButtonSize.Small,
                                        enabled = !saving && matches.isNotEmpty()
                                    )
                                    Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                                    WtaButton(
                                        onClick = { replaceAllMatches() },
                                        text = Strings.codeEditorReplaceAll,
                                        variant = WtaButtonVariant.Outlined,
                                        size = WtaButtonSize.Small,
                                        enabled = !saving && searchQuery.isNotBlank() && matches.isNotEmpty()
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(scheme.background)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(verticalScrollState)
                    ) {
                        if (showGutter) Spacer(Modifier.width(gutterWidth))
                        BasicTextField(
                            readOnly = saving,
                            value = textFieldValue,
                            onValueChange = { textFieldValue = it },
                            textStyle = editorTextStyle,
                            cursorBrush = SolidColor(colors.primary),
                            visualTransformation = transformation,
                            onTextLayout = { textLayout = it },
                            modifier = Modifier
                                .focusRequester(editorFocus)
                                .onFocusChanged { editorFocused = it.isFocused }
                                .fillMaxWidth()
                                .then(
                                    if (softWrap) {
                                        Modifier
                                    } else {
                                        Modifier.horizontalScroll(horizontalScrollState)
                                    }
                                )
                                .padding(
                                    start = textInset,
                                    top = 8.dp,
                                    end = 8.dp,
                                    bottom = 8.dp
                                )
                                .drawBehind {
                                    val layout = textLayout ?: return@drawBehind
                                    val rect = layout.getCursorRect(cursor.coerceAtMost(layout.layoutInput.text.length))
                                    drawRect(
                                        color = scheme.foreground.copy(alpha = 0.06f),
                                        topLeft = Offset(0f, rect.top),
                                        size = Size(size.width, rect.height)
                                    )
                                },
                            decorationBox = { innerTextField ->
                                Box {
                                    if (codeText.isEmpty()) {
                                        Text(
                                            text = placeholder,
                                            style = editorTextStyle.copy(color = scheme.muted)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                    if (showGutter) {
                        EditorLineNumbers(
                            layout = textLayout,
                            scrollState = verticalScrollState,
                            current = cursorLine,
                            style = editorTextStyle,
                            color = scheme.gutter,
                            selectedColor = colors.primary,
                            modifier = Modifier.width(gutterWidth).fillMaxHeight()
                        )
                    }
                    EditorScrollbar(
                        scrollState = verticalScrollState,
                        color = scheme.foreground.copy(alpha = 0.28f),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(5.dp)
                            .padding(vertical = 4.dp, horizontal = 1.dp)
                    )
                    if (!softWrap) {
                        EditorScrollbar(
                            scrollState = horizontalScrollState,
                            color = scheme.foreground.copy(alpha = 0.28f),
                            horizontal = true,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(5.dp)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                WtaDivider()
                Surface(color = colors.surfaceContainerLow) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        val charCount = codeText.length
                        val selection = textFieldValue.selection
                        val positionLabel = if (selection.collapsed) {
                            Strings.codeEditorPosition(cursorLine, cursor - lineStarts[cursorLine - 1] + 1)
                        } else {
                            Strings.codeEditorSelectionCount(selection.length)
                        }
                        WtaInfoChip(
                            label = Strings.codeEditorLineCount(lineCount),
                            icon = Icons.Rounded.FormatLineSpacing
                        )
                        WtaInfoChip(
                            label = Strings.codeEditorCharCount(charCount),
                            icon = Icons.Rounded.DataObject
                        )
                        WtaInfoChip(
                            label = positionLabel,
                            modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                            icon = if (selection.collapsed) {
                                Icons.Rounded.MyLocation
                            } else {
                                Icons.Rounded.TextFields
                            }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        WtaInfoChip(
                            label = language,
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            emphasized = true
                        )
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        WtaAlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            icon = Icons.Rounded.EditNote,
            title = Strings.unsavedChangesTitle,
            text = Strings.unsavedChangesMessage,
            confirmButton = {
                WtaButton(
                    onClick = {
                        showDiscardConfirm = false
                        onDismiss()
                    },
                    text = Strings.discardChanges,
                    variant = WtaButtonVariant.Destructive,
                    size = WtaButtonSize.Small
                )
            },
            dismissButton = {
                WtaButton(
                    onClick = { showDiscardConfirm = false },
                    text = Strings.keepEditing,
                    variant = WtaButtonVariant.Tonal,
                    size = WtaButtonSize.Small
                )
            }
        )
    }
}

private fun ScrollState.targetForRange(start: Float, end: Float): Int? {
    if (start >= value && end <= value + viewportSize) return null
    return (start - viewportSize * 0.3f).toInt().coerceIn(0, maxValue)
}

@Composable
private fun EditorLineNumbers(
    layout: TextLayoutResult?,
    scrollState: ScrollState,
    current: Int,
    style: TextStyle,
    color: Color,
    selectedColor: Color,
    modifier: Modifier
) {
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }
    Canvas(modifier) {
        if (layout == null) return@Canvas
        val origin = 8.dp.roundToPx() - scrollState.value.toFloat()
        val first = layout.getLineForVerticalPosition(-origin)
        val last = layout.getLineForVerticalPosition(size.height - origin)
        val rtl = layoutDirection == LayoutDirection.Rtl
        paint.textAlign = if (rtl) android.graphics.Paint.Align.LEFT else android.graphics.Paint.Align.RIGHT
        val x = if (rtl) 8.dp.toPx() else size.width - 8.dp.toPx()
        paint.textSize = style.fontSize.toPx()
        clipRect {
            for (line in first..last) {
                val active = line + 1 == current
                paint.color = (if (active) selectedColor else color).toArgb()
                paint.isFakeBoldText = active
                val baseline = origin + layout.getLineBaseline(line)
                drawContext.canvas.nativeCanvas.drawText((line + 1).toString(), x, baseline, paint)
            }
        }
    }
}

@Composable
private fun EditorScrollbar(
    scrollState: ScrollState,
    color: Color,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false
) {
    Canvas(modifier = modifier) {
        val maxValue = scrollState.maxValue
        if (maxValue <= 0) return@Canvas
        val viewport = scrollState.viewportSize.toFloat().coerceAtLeast(1f)
        val thumbFraction = (viewport / (viewport + maxValue)).coerceIn(0.08f, 1f)
        val progress = scrollState.value.toFloat() / maxValue
        val trackLength = if (horizontal) size.width else size.height
        val thickness = if (horizontal) size.height else size.width
        val thumbLength = (trackLength * thumbFraction).coerceAtLeast(24.dp.toPx())
            .coerceAtMost(trackLength)
        val thumbOffset = (trackLength - thumbLength) * progress
        val corner = CornerRadius(thickness / 2f)
        drawRoundRect(
            color = color,
            topLeft = if (horizontal) Offset(thumbOffset, 0f) else Offset(0f, thumbOffset),
            size = if (horizontal) Size(thumbLength, thickness) else Size(thickness, thumbLength),
            cornerRadius = corner
        )
    }
}

internal fun findMatchRanges(
    text: String,
    query: String,
    matchCase: Boolean
): List<TextRange> {
    if (query.isEmpty()) return emptyList()
    val ranges = mutableListOf<TextRange>()
    var start = 0
    while (start <= text.length - query.length) {
        val index = text.indexOf(query, startIndex = start, ignoreCase = !matchCase)
        if (index < 0) break
        ranges.add(TextRange(index, index + query.length))
        start = index + query.length
    }
    return ranges
}

internal fun replaceAllMatches(
    text: String,
    query: String,
    replacement: String,
    matchCase: Boolean
): String {
    if (query.isEmpty()) return text
    return text.replace(query, replacement, ignoreCase = !matchCase)
}
