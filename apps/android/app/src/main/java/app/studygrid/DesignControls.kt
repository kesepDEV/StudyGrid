package app.studygrid

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable internal fun StudyInput(
 value:String, onValueChange:(String)->Unit, modifier:Modifier=Modifier,
 label:@Composable ()->Unit, singleLine:Boolean=true,
 keyboardOptions:KeyboardOptions=KeyboardOptions.Default,
 visualTransformation:VisualTransformation=VisualTransformation.None
){
 OutlinedTextField(value=value,onValueChange=onValueChange,modifier=modifier.fillMaxWidth(),label=label,
 singleLine=singleLine,keyboardOptions=keyboardOptions,visualTransformation=visualTransformation,
 shape=RoundedCornerShape(12.dp),colors=OutlinedTextFieldDefaults.colors(
 focusedTextColor=Color(0xFFF5F4F8),unfocusedTextColor=Color(0xFFF5F4F8),
 focusedContainerColor=Color(0xFF222226),unfocusedContainerColor=Color(0xFF222226),
 focusedBorderColor=Color(0xFFC8B5FF),unfocusedBorderColor=Color(0xFF57565D),
 focusedLabelColor=Color(0xFFD4C4FF),unfocusedLabelColor=Color(0xFFC4C1CB)))
}

