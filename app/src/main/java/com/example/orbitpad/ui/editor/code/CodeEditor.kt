package com.example.orbitpad.ui.editor.code

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orbitpad.domain.content.CodeLanguage
import com.example.orbitpad.domain.content.CodeSnippet
import com.example.orbitpad.domain.content.CodeSnippets
import com.example.orbitpad.domain.content.CompletionKind
import com.example.orbitpad.domain.content.CompletionResult
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.NoteTitleField
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun CodeEditor(
    vm: CodeEditorViewModel,
    contentPadding: PaddingValues,
    snackbar: SnackbarHostState,
    isViewerMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val language = vm.language
    if (language == null && isViewerMode) {
        // Nothing written yet, and picking a language is editing.
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            Text(
                "No code yet",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    if (language == null) {
        LanguageOnboarding(
            onPick = vm::selectLanguage,
            modifier = modifier
                .fillMaxSize()
                .padding(contentPadding),
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val codeRequester = remember { FocusRequester() }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showOptionsDialog by rememberSaveable { mutableStateOf(false) }
    var showSnippetsDialog by rememberSaveable { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = if (isDark) CodeSyntaxPalette.Dark else CodeSyntaxPalette.Light
    val outputTransformation = remember(language, palette) { CodeOutputTransformation(language, palette) }

    // Derived so the header, title and dock don't recompose on every keystroke, only when the
    // suggestion list itself changes (currentCompletions returns a shared empty instance).
    val completions by remember(language) {
        derivedStateOf(structuralEqualityPolicy()) { vm.currentCompletions() }
    }

    LaunchedEffect(vm.requestEditorFocus) {
        if (vm.requestEditorFocus) {
            codeRequester.requestFocus()
            vm.consumeFocus()
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        NoteTitleField(
            value = vm.title,
            onValueChange = vm::updateTitle,
            titleStyle = vm.titleStyle,
            onTitleStyleChange = vm::updateTitleStyle,
            onDone = { codeRequester.requestFocus() },
            readOnly = isViewerMode,
        )

        Spacer(Modifier.height(14.dp))
        CodeHeaderBar(
            language = language,
            onChangeLanguage = { showLanguageDialog = true },
            onFormat = {
                val msg = when (vm.formatCode()) {
                    CodeEditorViewModel.FormatOutcome.FORMATTED -> "Formatted ${language.displayName}"
                    CodeEditorViewModel.FormatOutcome.UNCHANGED -> "Already formatted"
                    CodeEditorViewModel.FormatOutcome.EMPTY -> "Nothing to format yet"
                }
                scope.launch { snackbar.showSnackbar(msg) }
            },
            onCopy = {
                val copied = vm.copyCode(context)
                scope.launch {
                    snackbar.showSnackbar(if (copied) "Code copied" else "Nothing to copy yet")
                }
            },
            onOpenOptions = { showOptionsDialog = true },
            isViewerMode = isViewerMode,
        )

        Spacer(Modifier.height(14.dp))
        CodeSurface(
            vm = vm,
            language = language,
            isDark = isDark,
            outputTransformation = outputTransformation,
            focusRequester = codeRequester,
            onOpenOptions = { showOptionsDialog = true },
            isViewerMode = isViewerMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        if (!isViewerMode) {
            Spacer(Modifier.height(12.dp))
            CodeAccessoryBar(
                language = language,
                completions = completions,
                onComplete = { item -> vm.applyCompletion(completions, item) },
                onTab = vm::insertTab,
                onOutdent = vm::outdent,
                onToggleComment = {
                    vm.toggleComment()
                },
                onDuplicateLine = vm::duplicateLine,
                onOpenSnippets = { showSnippetsDialog = true },
                onToken = vm::insertToken,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        } else {
            Spacer(Modifier.height(14.dp))
        }
    }

    if (showLanguageDialog && !isViewerMode) {
        LanguagePickerDialog(
            current = language,
            onPick = {
                vm.selectLanguage(it)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showOptionsDialog && !isViewerMode) {
        CodeOptionsDialog(
            vm = vm,
            language = language,
            onOpenSnippets = {
                showOptionsDialog = false
                showSnippetsDialog = true
            },
            onClear = {
                vm.clearCode()
                showOptionsDialog = false
                scope.launch { snackbar.showSnackbar("Cleared snippet (tap Undo to restore)") }
            },
            onDismiss = { showOptionsDialog = false },
        )
    }

    if (showSnippetsDialog && !isViewerMode) {
        SnippetsDialog(
            language = language,
            onInsert = { snippet ->
                vm.insertSnippet(snippet)
                showSnippetsDialog = false
                codeRequester.requestFocus()
            },
            onDismiss = { showSnippetsDialog = false },
        )
    }
}

@Composable
private fun LanguageOnboarding(
    onPick: (CodeLanguage, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var withStarterTemplate by rememberSaveable { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(14.dp),
            ) {
                OrbitIcon(
                    OrbitGlyph.Code,
                    contentDescription = null,
                    size = 28.dp,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Choose a language", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Syntax highlighting, smart indent, snippets & formatting — 100% offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))

        // Toggle between starting blank vs pre-filled starter snippet
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(4.dp),
            ) {
                StarterModeChip(
                    label = "Blank file",
                    selected = !withStarterTemplate,
                    onClick = { withStarterTemplate = false },
                )
                StarterModeChip(
                    label = "Starter snippet",
                    selected = withStarterTemplate,
                    onClick = { withStarterTemplate = true },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            CodeLanguage.entries.chunked(2).forEach { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    pair.forEach { lang ->
                        LanguageGridCard(
                            language = lang,
                            onClick = { onPick(lang, withStarterTemplate) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StarterModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun LanguageGridCard(
    language: CodeLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(language.accentHex)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
                ) {
                    Text(
                        text = language.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = ".${language.extension}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                language.displayName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                language.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CodeHeaderBar(
    language: CodeLanguage,
    onChangeLanguage: () -> Unit,
    onFormat: () -> Unit,
    onCopy: () -> Unit,
    onOpenOptions: () -> Unit,
    isViewerMode: Boolean = false,
) {
    val accent = Color(language.accentHex)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            onClick = onChangeLanguage,
            enabled = !isViewerMode,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    language.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
                if (!isViewerMode) {
                    OrbitIcon(
                        OrbitGlyph.Chevron,
                        contentDescription = "Change language",
                        size = 13.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (!isViewerMode) Surface(
            onClick = onFormat,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            ) {
                OrbitIcon(OrbitGlyph.Format, contentDescription = null, size = 14.dp, tint = MaterialTheme.colorScheme.primary)
                Text(
                    "Format",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Surface(
            onClick = onCopy,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                OrbitIcon(OrbitGlyph.Copy, contentDescription = null, size = 14.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Copy",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isViewerMode) Surface(
            onClick = onOpenOptions,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.semantics { contentDescription = "Code options" },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            ) {
                OrbitIcon(OrbitGlyph.Tools, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CodeSurface(
    vm: CodeEditorViewModel,
    language: CodeLanguage,
    isDark: Boolean,
    outputTransformation: CodeOutputTransformation,
    focusRequester: FocusRequester,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
    isViewerMode: Boolean = false,
) {
    val contentColor = LocalContentColor.current
    val lineHeightSp = (vm.fontSizeSp * 1.5f).roundToInt()
    val codeTextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = vm.fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        color = contentColor,
    )
    val gutterTextSizeSp = (vm.fontSizeSp - 2).coerceAtLeast(10)
    val gutterStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = gutterTextSizeSp.sp,
        fontFeatureSettings = "tnum",
    )

    val rawText = vm.codeState.text
    val rawString = rawText.toString()
    val lineStartOffsets = remember(rawString) {
        buildList {
            add(0)
            for (i in rawString.indices) {
                if (rawString[i] == '\n') add(i + 1)
            }
        }
    }
    val lineCount = lineStartOffsets.size
    val cursorPos = remember(rawString, vm.codeState.selection.start) {
        vm.cursorLineAndColumn()
    }
    val cursorLine = cursorPos.first
    val cursorCol = cursorPos.second
    val gutterWidth = when {
        lineCount >= 1000 -> 46.dp
        lineCount >= 100 -> 40.dp
        else -> 34.dp
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val surfaceColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f)
    }
    val chromeTint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.72f else 0.78f)
    val activeLineHighlight = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.09f else 0.07f)
    val accent = Color(language.accentHex)

    // Indent guides and the bracket pair at the cursor (see CodeStructure).
    val indentUnitColumns = vm.resolvedIndentUnit.length
    val indentLevels = remember(rawString, indentUnitColumns, vm.resolvedTabSize) {
        CodeStructure.indentLevels(rawString, lineStartOffsets, indentUnitColumns, vm.resolvedTabSize)
    }
    val tokenSpans = remember(rawString, language) { CodeHighlighter.tokenize(rawString, language) }
    val selection = vm.codeState.selection
    val bracketPair = remember(rawString, selection, tokenSpans) {
        if (!selection.collapsed) null else CodeStructure.matchingBracket(rawString, selection.start, tokenSpans)
    }
    // The guide of the block the cursor sits in: one level out from the cursor line, over the
    // contiguous lines that are at least that deep.
    val activeGuide = remember(indentLevels, cursorLine) {
        val idx = (cursorLine - 1).coerceIn(0, (indentLevels.size - 1).coerceAtLeast(0))
        val level = (indentLevels.getOrElse(idx) { 0 }) - 1
        if (level < 0) null else {
            var first = idx
            while (first > 0 && indentLevels[first - 1] > level) first--
            var last = idx
            while (last < indentLevels.lastIndex && indentLevels[last + 1] > level) last++
            Triple(level, first, last)
        }
    }
    val guideColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.14f else 0.16f)
    val activeGuideColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    val bracketFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val bracketBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    val charMeasurer = rememberTextMeasurer(cacheSize = 2)
    val charWidthPx = remember(codeTextStyle) { charMeasurer.measure("0000000000", codeTextStyle).size.width / 10f }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxSize()) {
            // Top IDE chrome strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeTint)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "${fileSlug(vm.title)}.${language.extension}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                MiniChromeChip(
                    label = if (vm.wordWrap) "Wrap on" else "Wrap",
                    active = vm.wordWrap,
                    leadingIcon = {
                        OrbitIcon(
                            OrbitGlyph.Wrap,
                            contentDescription = null,
                            size = 12.dp,
                            tint = if (vm.wordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = vm::toggleWordWrap,
                )
                // Opens Code options (which can clear the snippet), so it's an editing control.
                if (!isViewerMode) {
                    Spacer(Modifier.width(6.dp))
                    MiniChromeChip(
                        label = "${vm.fontSizeSp}sp · Tab ${vm.resolvedTabSize}",
                        active = false,
                        onClick = onOpenOptions,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            // Code canvas + optional line number gutter
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val minHeight = maxHeight
                val minCodeWidth = (maxWidth - if (vm.showLineNumbers) gutterWidth + 1.dp else 0.dp).coerceAtLeast(120.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(vScroll)
                        .height(IntrinsicSize.Min)
                        .defaultMinSize(minHeight = minHeight),
                ) {
                    if (vm.showLineNumbers) {
                        LineNumberGutter(
                            lineCount = lineCount,
                            lineStartOffsets = lineStartOffsets,
                            activeLogicalLine = cursorLine,
                            textLayout = textLayout,
                            gutterWidth = gutterWidth,
                            gutterStyle = gutterStyle,
                            activeHighlight = activeLineHighlight,
                            isDark = isDark,
                        )
                        VerticalDivider(
                            Modifier.fillMaxHeight(),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        )
                    }

                    val horizontalMod = if (vm.wordWrap) {
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    } else {
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .horizontalScroll(hScroll)
                    }

                    Box(horizontalMod) {
                        BasicTextField(
                            state = vm.codeState,
                            lineLimits = TextFieldLineLimits.MultiLine(),
                            readOnly = isViewerMode,
                            textStyle = codeTextStyle,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            inputTransformation = vm.autoAssistTransformation,
                            outputTransformation = outputTransformation,
                            onTextLayout = { getResult -> textLayout = getResult() },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Ascii,
                            ),
                            modifier = Modifier
                                .then(
                                    if (vm.wordWrap) Modifier.fillMaxWidth().defaultMinSize(minHeight = minHeight)
                                    else Modifier.defaultMinSize(minWidth = minCodeWidth, minHeight = minHeight),
                                )
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent { event ->
                                    if (!isViewerMode && event.type == KeyEventType.KeyDown && event.key == Key.Tab) {
                                        if (event.isShiftPressed) vm.outdent() else vm.insertTab()
                                        true
                                    } else {
                                        false
                                    }
                                },
                            decorator = { inner ->
                                val horizPadPx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
                                Box(
                                    Modifier.drawBehind {
                                        val layout = textLayout ?: return@drawBehind
                                        val textLength = layout.layoutInput.text.length
                                        val safeOffset = vm.codeState.selection.start.coerceIn(0, textLength)
                                        val visualLine = layout.getLineForOffset(safeOffset)
                                        val top = layout.getLineTop(visualLine)
                                        val bottom = layout.getLineBottom(visualLine)
                                        drawRect(
                                            color = activeLineHighlight,
                                            topLeft = Offset(-horizPadPx, top),
                                            size = Size(size.width + horizPadPx * 2f, (bottom - top).coerceAtLeast(1f)),
                                        )

                                        // Indent guides, only for lines inside the visible window.
                                        val unitPx = charWidthPx * indentUnitColumns
                                        val strokePx = 1.dp.toPx()
                                        val padTopPx = 14.dp.toPx()
                                        val visibleTop = vScroll.value - padTopPx
                                        val visibleBottom = visibleTop + vScroll.viewportSize + padTopPx * 2
                                        if (unitPx > 0f && indentLevels.size == lineStartOffsets.size) {
                                            for (line in indentLevels.indices) {
                                                val levels = indentLevels[line]
                                                if (levels == 0) continue
                                                val firstVisual = layout.getLineForOffset(lineStartOffsets[line].coerceIn(0, textLength))
                                                val lastVisual = if (line + 1 < lineStartOffsets.size) {
                                                    layout.getLineForOffset((lineStartOffsets[line + 1] - 1).coerceIn(0, textLength))
                                                } else {
                                                    layout.lineCount - 1
                                                }
                                                val lineTop = layout.getLineTop(firstVisual)
                                                val lineBottom = layout.getLineBottom(lastVisual)
                                                if (lineBottom < visibleTop || lineTop > visibleBottom) continue
                                                for (level in 0 until levels) {
                                                    val x = level * unitPx + strokePx
                                                    val active = activeGuide != null && activeGuide.first == level &&
                                                        line in activeGuide.second..activeGuide.third
                                                    drawLine(
                                                        color = if (active) activeGuideColor else guideColor,
                                                        start = Offset(x, lineTop),
                                                        end = Offset(x, lineBottom),
                                                        strokeWidth = strokePx,
                                                    )
                                                }
                                            }
                                        }

                                        // Matching bracket pair at the cursor.
                                        bracketPair?.let { pair ->
                                            val radius = CornerRadius(3.dp.toPx())
                                            listOf(pair.first, pair.second).forEach { offset ->
                                                if (offset !in 0 until textLength) return@forEach
                                                val box = layout.getBoundingBox(offset)
                                                drawRoundRect(bracketFill, box.topLeft, box.size, radius)
                                                drawRoundRect(bracketBorder, box.topLeft, box.size, radius, style = Stroke(strokePx))
                                            }
                                        }
                                    },
                                ) {
                                    if (rawText.isEmpty() && !isViewerMode) {
                                        Text(
                                            text = placeholderFor(language),
                                            style = codeTextStyle.copy(color = contentColor.copy(alpha = 0.34f)),
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                }
            }

            // Bottom telemetry / status bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeTint.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "Ln $cursorLine, Col $cursorCol",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                val flags = buildList {
                    add("$lineCount ${if (lineCount == 1) "line" else "lines"}")
                    add("${rawText.length} ch")
                    if (!vm.autoClosePairs) add("pairs off")
                }.joinToString(" · ")
                Text(
                    text = flags,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }
        }
    }
}

/**
 * Line numbers drawn straight from the code's [TextLayoutResult]: each number sits on the
 * baseline of its logical line's first visual row, so it stays aligned at every font size, with
 * word wrap on or off, and one draw pass replaces a Text composable per line.
 */
@Composable
private fun LineNumberGutter(
    lineCount: Int,
    lineStartOffsets: List<Int>,
    activeLogicalLine: Int,
    textLayout: TextLayoutResult?,
    gutterWidth: androidx.compose.ui.unit.Dp,
    gutterStyle: TextStyle,
    activeHighlight: Color,
    isDark: Boolean,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.46f)
    val gutterBg = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.42f else 0.52f)
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val activeStyle = remember(gutterStyle, activeColor) {
        gutterStyle.copy(color = activeColor, fontWeight = FontWeight.SemiBold)
    }
    val inactiveStyle = remember(gutterStyle, inactiveColor) { gutterStyle.copy(color = inactiveColor) }

    Box(
        Modifier
            .width(gutterWidth)
            .fillMaxHeight()
            .background(gutterBg)
            .drawBehind {
                val layout = textLayout ?: return@drawBehind
                val textLength = layout.layoutInput.text.length
                // Matches the 14.dp padding around the text field, so both share one origin.
                val originY = 14.dp.toPx()
                val endPad = 8.dp.toPx()
                fun visualLineOf(logical: Int) =
                    layout.getLineForOffset(lineStartOffsets[logical].coerceIn(0, textLength))
                for (idx in 0 until lineCount) {
                    val visual = visualLineOf(idx)
                    val isActive = idx + 1 == activeLogicalLine
                    if (isActive) {
                        val top = layout.getLineTop(visual)
                        val bottom = if (idx + 1 < lineCount) {
                            layout.getLineTop(visualLineOf(idx + 1))
                        } else {
                            layout.getLineBottom(layout.lineCount - 1)
                        }
                        drawRect(
                            color = activeHighlight,
                            topLeft = Offset(0f, originY + top),
                            size = Size(size.width, (bottom - top).coerceAtLeast(1f)),
                        )
                    }
                    val number = measurer.measure((idx + 1).toString(), if (isActive) activeStyle else inactiveStyle)
                    drawText(
                        textLayoutResult = number,
                        topLeft = Offset(
                            x = size.width - endPad - number.size.width,
                            y = originY + layout.getLineBaseline(visual) - number.firstBaseline,
                        ),
                    )
                }
            },
    )
}

@Composable
private fun MiniChromeChip(
    label: String,
    active: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            if (leadingIcon != null) leadingIcon()
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CodeAccessoryBar(
    language: CodeLanguage,
    completions: CompletionResult,
    onComplete: (com.example.orbitpad.domain.content.CodeCompletion) -> Unit,
    onTab: () -> Unit,
    onOutdent: () -> Unit,
    onToggleComment: () -> Unit,
    onDuplicateLine: () -> Unit,
    onOpenSnippets: () -> Unit,
    onToken: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val panelColor = OrbitSurfaces.panelColor()
    val hasOverflow by remember { derivedStateOf { scrollState.maxValue > 0 } }
    val canScrollForward by remember { derivedStateOf { scrollState.canScrollForward } }
    val canScrollBackward by remember { derivedStateOf { scrollState.canScrollBackward } }

    Column(modifier = modifier.fillMaxWidth()) {
        // Dedicated suggestion strip so typing completions never push Tab/quick tokens off-screen.
        AnimatedVisibility(
            visible = completions.items.isNotEmpty(),
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = panelColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    completions.items.forEach { item ->
                        CompletionChip(item = item, onClick = { onComplete(item) })
                    }
                }
            }
        }

        // Main command & quick-token dock with edge fades + interactive scroll indicator
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = panelColor,
            border = OrbitSurfaces.panelBorder(),
            shadowElevation = OrbitSurfaces.panelShadow(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .padding(horizontal = 2.dp),
                    ) {
                        AccessoryChip(label = "⇥ Tab", style = AccessoryChipStyle.PRIMARY, onClick = onTab)
                        AccessoryChip(label = "⇤", style = AccessoryChipStyle.NEUTRAL, onClick = onOutdent)
                        language.commentPrefix?.let { prefix ->
                            AccessoryChip(
                                label = prefix.trim(),
                                style = AccessoryChipStyle.NEUTRAL,
                                onClick = onToggleComment,
                            )
                        }
                        AccessoryChip(label = "Dup", style = AccessoryChipStyle.NEUTRAL, onClick = onDuplicateLine)
                        AccessoryChip(label = "{…}", style = AccessoryChipStyle.ACCENT, onClick = onOpenSnippets)
                        VerticalDivider(
                            Modifier
                                .height(20.dp)
                                .padding(horizontal = 3.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        language.quickTokens.forEach { token ->
                            AccessoryChip(label = token, style = AccessoryChipStyle.NEUTRAL, onClick = { onToken(token) })
                        }
                    }

                    val startFadeAlpha by animateFloatAsState(if (canScrollBackward) 1f else 0f, label = "codeStartFade")
                    val endFadeAlpha by animateFloatAsState(if (canScrollForward) 1f else 0f, label = "codeEndFade")

                    if (startFadeAlpha > 0f) {
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(14.dp)
                                .height(32.dp)
                                .background(Brush.horizontalGradient(listOf(panelColor.copy(alpha = startFadeAlpha), Color.Transparent))),
                        )
                    }
                    if (endFadeAlpha > 0f) {
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .width(18.dp)
                                .height(32.dp)
                                .background(Brush.horizontalGradient(listOf(Color.Transparent, panelColor.copy(alpha = endFadeAlpha)))),
                        )
                    }
                }

                if (hasOverflow) {
                    val indicatorBg = if (canScrollForward) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                    }
                    val indicatorTint = if (canScrollForward) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .width(26.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(indicatorBg)
                            .clickable(role = Role.Button) {
                                scope.launch {
                                    scrollState.animateScrollTo(if (canScrollForward) scrollState.maxValue else 0)
                                }
                            }
                            .semantics {
                                contentDescription = if (canScrollForward) "More code tools to the right" else "Scroll code tools left"
                            },
                    ) {
                        OrbitIcon(
                            glyph = if (canScrollForward) OrbitGlyph.Forward else OrbitGlyph.Back,
                            contentDescription = null,
                            tint = indicatorTint,
                            size = 14.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletionChip(
    item: com.example.orbitpad.domain.content.CodeCompletion,
    onClick: () -> Unit,
) {
    val kindTag = when (item.kind) {
        CompletionKind.TAG -> "TAG"
        CompletionKind.ATTR -> "ATTR"
        CompletionKind.KEYWORD -> "KW"
        CompletionKind.SNIPPET -> "SNIP"
        CompletionKind.SYMBOL -> "SYM"
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = kindTag,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private enum class AccessoryChipStyle { PRIMARY, ACCENT, NEUTRAL }

@Composable
private fun AccessoryChip(label: String, style: AccessoryChipStyle, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val bg = when (style) {
        AccessoryChipStyle.PRIMARY -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        AccessoryChipStyle.ACCENT -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        AccessoryChipStyle.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.58f)
    }
    val textColor = when (style) {
        AccessoryChipStyle.PRIMARY -> MaterialTheme.colorScheme.primary
        AccessoryChipStyle.ACCENT -> MaterialTheme.colorScheme.secondary
        AccessoryChipStyle.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = textColor,
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    current: CodeLanguage,
    onPick: (CodeLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Select language", OrbitGlyph.Code) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                CodeLanguage.entries.chunked(2).forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        pair.forEach { lang ->
                            val selected = lang == current
                            val accent = Color(lang.accentHex)
                            Surface(
                                onClick = { onPick(lang) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            lang.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            ".${lang.extension}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (selected) {
                                        OrbitIcon(OrbitGlyph.Check, contentDescription = "Selected", size = 15.dp, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun CodeOptionsDialog(
    vm: CodeEditorViewModel,
    language: CodeLanguage,
    onOpenSnippets: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Code options", OrbitGlyph.Tools) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                // Font size selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Font size",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(12, 14, 16, 18).forEach { size ->
                            OptionChoicePill(
                                label = "${size}sp",
                                selected = vm.fontSizeSp == size,
                                onClick = { vm.setFontSize(size) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Indent width selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Indent width",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OptionChoicePill(
                            label = "Auto (${language.indentUnit.length})",
                            selected = vm.tabSizeOverride == null,
                            onClick = { vm.setTabSize(null) },
                            modifier = Modifier.weight(1.3f),
                        )
                        OptionChoicePill(
                            label = "2 spaces",
                            selected = vm.tabSizeOverride == 2,
                            onClick = { vm.setTabSize(2) },
                            modifier = Modifier.weight(1f),
                        )
                        OptionChoicePill(
                            label = "4 spaces",
                            selected = vm.tabSizeOverride == 4,
                            onClick = { vm.setTabSize(4) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OptionSwitchRow(
                    title = "Word wrap",
                    subtitle = "Wrap long lines within editor width",
                    checked = vm.wordWrap,
                    onCheckedChange = { vm.toggleWordWrap() },
                )
                OptionSwitchRow(
                    title = "Line numbers",
                    subtitle = "Show monospace line gutter",
                    checked = vm.showLineNumbers,
                    onCheckedChange = { vm.toggleLineNumbers() },
                )
                OptionSwitchRow(
                    title = "Auto-close pairs",
                    subtitle = "Pair brackets, quotes & HTML tags",
                    checked = vm.autoClosePairs,
                    onCheckedChange = { vm.toggleAutoClosePairs() },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        onClick = onOpenSnippets,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Insert snippet",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    Surface(
                        onClick = onClear,
                        enabled = vm.codeState.text.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(
                            alpha = if (vm.codeState.text.isNotEmpty()) 0.45f else 0.18f,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Clear code",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (vm.codeState.text.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun OptionChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
        )
    }
}

@Composable
private fun OptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SnippetsDialog(
    language: CodeLanguage,
    onInsert: (CodeSnippet) -> Unit,
    onDismiss: () -> Unit,
) {
    val snippets = remember(language) { CodeSnippets.forLanguage(language) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("${language.displayName} snippets", OrbitGlyph.Code) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                snippets.forEach { snippet ->
                    Surface(
                        onClick = { onInsert(snippet) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(snippet.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "+ Insert",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                snippet.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Text(
                                    text = snippet.body,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 15.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun fileSlug(title: String): String {
    val slug = title.trim()
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    return slug.ifBlank { "snippet" }
}

private fun placeholderFor(language: CodeLanguage): String = when (language) {
    CodeLanguage.HTML -> "<!-- Start writing HTML -->"
    CodeLanguage.CSS -> "/* Start writing CSS */"
    CodeLanguage.PYTHON -> "# Start writing Python"
    CodeLanguage.JAVASCRIPT -> "// Start writing JavaScript"
    CodeLanguage.TYPESCRIPT -> "// Start writing TypeScript"
    CodeLanguage.KOTLIN -> "// Start writing Kotlin"
    CodeLanguage.JSON -> "{\n  \"key\": \"value\"\n}"
    CodeLanguage.SQL -> "-- Start writing SQL"
}
