package com.nuvio.tv.ui.screens.stream

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.ui.theme.NuvioTheme

internal fun Stream.matchesSearchTerms(terms: List<String>): Boolean {
    val haystack = buildString {
        name?.let { append(it).append(' ') }
        title?.let { append(it).append(' ') }
        description?.let { append(it).append(' ') }
        append(addonName).append(' ')
        behaviorHints?.filename?.let { append(it).append(' ') }
        badges.forEach { badge -> append(badge.name).append(' ') }
    }.lowercase()
    return terms.all { haystack.contains(it) }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StreamSearchEmptyState(
    onClearSearch: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(NuvioTheme.spacing.xxl)
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            modifier = Modifier.size(NuvioTheme.spacing.xxxl),
            tint = NuvioTheme.extendedColors.textSecondary
        )

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

        Text(
            text = stringResource(R.string.streams_search_no_results),
            style = MaterialTheme.typography.bodyLarge,
            color = NuvioTheme.extendedColors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StreamSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onNavigateDown: () -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var isEditing by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(NuvioTheme.radii.md))
            .background(
                if (isFocused || isEditing) NuvioTheme.colors.BackgroundCard
                else NuvioTheme.colors.BackgroundCard.copy(alpha = 0.5f)
            )
            .border(
                width = if (isFocused || isEditing) 1.5.dp else 1.dp,
                color = if (isFocused || isEditing) NuvioTheme.colors.FocusRing else NuvioTheme.colors.Border,
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = if (isFocused || isEditing) NuvioTheme.colors.FocusRing else NuvioTheme.colors.TextTertiary,
            modifier = Modifier.size(18.dp)
        )

        Spacer(modifier = Modifier.width(8.dp))

        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (!focusState.isFocused && isEditing) {
                        isEditing = false
                        keyboardController?.hide()
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                if (!isEditing) {
                                    isEditing = true
                                    keyboardController?.show()
                                    true
                                } else {
                                    false
                                }
                            }
                            KeyEvent.KEYCODE_BACK -> {
                                if (isEditing) {
                                    isEditing = false
                                    keyboardController?.hide()
                                    true
                                } else if (query.isNotEmpty()) {
                                    onQueryChange("")
                                    true
                                } else {
                                    false
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (isEditing) {
                                    isEditing = false
                                    keyboardController?.hide()
                                    false
                                } else {
                                    onNavigateDown()
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (isEditing) {
                                    isEditing = false
                                    keyboardController?.hide()
                                }
                                false
                            }
                            else -> false
                        }
                    } else false
                },
            readOnly = !isEditing,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                color = NuvioTheme.colors.TextPrimary,
                textDirection = TextDirection.Content
            ),
            cursorBrush = SolidColor(if (isEditing) NuvioTheme.colors.FocusRing else Color.Transparent),
            keyboardOptions = KeyboardOptions.Default.copy(
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    isEditing = false
                    keyboardController?.hide()
                }
            ),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.streams_search_placeholder),
                            color = NuvioTheme.colors.TextTertiary,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
                        )
                    }
                    innerTextField()
                }
            }
        )

        if (query.isNotEmpty()) {
            IconButton(
                onClick = {
                    onQueryChange("")
                    if (isEditing) {
                        isEditing = false
                        keyboardController?.hide()
                    }
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.streams_search_clear),
                    tint = NuvioTheme.colors.TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
