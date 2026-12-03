package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

/*
 * The look's controls for the settings screens (DESIGN.md: square, light blocks, accent fill for the primary and the
 * selected, caps buttons). They have their own names: nothing here replaces a Material control by shadowing it.
 */

/** A button's label in caps (Compose has no text-transform). */
@Composable
internal fun CapsText(text: String) = Text(text.uppercase(), maxLines = 2, overflow = TextOverflow.Ellipsis)

private val ButtonText = TextStyle(fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.08.em)

/** A caps button: 14 % block, or accent fill with black text when [primary]. Disabled: 5 % block, muted text, still a (disabled) button. */
@Composable
internal fun LookButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val ink = if (!enabled) Colors.dim else if (primary) Color.Black else Colors.text
    val fill = if (!enabled) block(5) else if (primary) Colors.accent else block(14)
    CompositionLocalProvider(LocalContentColor provides ink, LocalTextStyle provides ButtonText) {
        Row(modifier.defaultMinSize(minHeight = 48.dp).background(fill).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** A chip: 10 % block, accent fill with black text when selected. One of a group, so a radio button for a screen reader. */
@Composable
internal fun LookChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
             /** Role.Checkbox for chips where several can be on at once. */ role: Role = Role.RadioButton) {
    CompositionLocalProvider(LocalContentColor provides if (selected) Color.Black else Colors.text,
        LocalTextStyle provides TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)) {
        Box(modifier.minimumInteractiveComponentSize().padding(bottom = 3.dp)) {
            Box(Modifier.background(if (selected) Colors.accent else block(10))
                .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)) { label() }
        }
    }
}

/** Square box: 16 % empty, light with a black check when ticked. */
@Composable
internal fun LookCheck(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val base = if (onCheckedChange == null) modifier else modifier.toggleable(checked, enabled, Role.Checkbox, onValueChange = onCheckedChange)
    Box(base.minimumInteractiveComponentSize().size(20.dp).alpha(if (enabled) 1f else 0.5f).background(if (checked) Colors.text else block(16)), contentAlignment = Alignment.Center) {
        if (checked) Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
    }
}

/** A gap between blocks of settings: nothing is drawn (no dividers in this look). */
@Composable
internal fun LookGap(modifier: Modifier = Modifier) = Spacer(modifier)

/**
 * A field as a block (8 %, 14 % focused), accent caret; an error shows as a red line under it and a red-tinted block (Colors.unknown).
 * Its [label] is a caps label above it (DESIGN.md), never inside; [placeholder] is the dim example in the empty field.
 */
@Composable
internal fun LookTextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                           textStyle: TextStyle = LocalTextStyle.current, label: String? = null, placeholder: String? = null,
                           trailingIcon: @Composable (() -> Unit)? = null, supportingText: @Composable (() -> Unit)? = null,
                           isError: Boolean = false, visualTransformation: VisualTransformation = VisualTransformation.None,
                           keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
                           singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE) {
    val field = @Composable { m: Modifier ->
        TextField(value, onValueChange, m, enabled, textStyle = textStyle, placeholder = placeholder?.let { { Text(it) } },
            trailingIcon = trailingIcon, supportingText = supportingText,
            isError = isError, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
            singleLine = singleLine, maxLines = maxLines, shape = RectangleShape,
            colors = TextFieldDefaults.colors(focusedContainerColor = block(14), unfocusedContainerColor = block(8),
                errorContainerColor = Colors.unknown.copy(alpha = 0.14f),
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Colors.unknown, cursorColor = Colors.accent, errorCursorColor = Colors.unknown,
                focusedPlaceholderColor = Colors.dim, unfocusedPlaceholderColor = Colors.dim))
    }
    if (label == null) field(modifier)
    else Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) { CapsLabel(label, color = if (isError) Colors.unknown else Colors.accent); field(Modifier.fillMaxWidth()) }
}
