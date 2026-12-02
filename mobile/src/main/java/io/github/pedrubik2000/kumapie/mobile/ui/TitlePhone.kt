package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun SquareBack(onBack: () -> Unit, modifier: Modifier = Modifier) =
    IconButton(onClick = onBack, modifier = modifier.background(Color.Black.copy(alpha = 0.45f))) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Colors.text)
    }

@Composable
internal fun TextCaps(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Text(text.uppercase(), color = Colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 1.sp,
        modifier = modifier.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccentSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, properties = DarkSheet, shape = RectangleShape, containerColor = Color.Black,
    dragHandle = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Colors.accent))
            Box(Modifier.padding(vertical = 10.dp).width(36.dp).height(3.dp).background(block(30)))
        }
    },
) {
    Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 26.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
internal fun SheetAction(text: String, onClick: () -> Unit) =
    Text(text, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.fillMaxWidth().background(block(6)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp))

@Composable
internal fun BlockField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                        keyboardOptions: KeyboardOptions = KeyboardOptions.Default, placeholder: String? = null) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CapsLabel(label)
        TextField(value, onChange, singleLine = true, keyboardOptions = keyboardOptions, shape = RectangleShape, modifier = Modifier.fillMaxWidth(),
            placeholder = placeholder?.let { { Text(it) } },
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = LookFonts.mono, fontSize = 15.sp),
            colors = TextFieldDefaults.colors(unfocusedContainerColor = block(8).compositeOver(Color.Black), focusedContainerColor = block(14).compositeOver(Color.Black),
                unfocusedIndicatorColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, cursorColor = Colors.accent,
                focusedTextColor = Colors.text, unfocusedTextColor = Colors.text, focusedPlaceholderColor = Colors.dim, unfocusedPlaceholderColor = Colors.dim))
    }
