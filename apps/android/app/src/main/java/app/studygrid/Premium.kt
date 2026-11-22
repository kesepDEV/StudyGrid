package app.studygrid

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
internal fun premiumTypography(): Typography {
 val family=FontFamily((100..900 step 100).map { weight ->
  Font(R.font.pretendard_variable,FontWeight(weight),variationSettings=FontVariation.Settings(FontVariation.weight(weight)))
 })
 fun type(size:Int,weight:Int)=TextStyle(fontFamily=family,fontWeight=FontWeight(weight),fontSize=size.sp,lineHeight=(size*1.42).sp,fontFeatureSettings="tnum")
 return Typography(displayLarge=type(48,600),displayMedium=type(40,600),displaySmall=type(36,600),headlineSmall=type(24,600),titleSmall=type(14,500),headlineLarge=type(34,600),headlineMedium=type(26,600),titleLarge=type(18,600),titleMedium=type(16,500),bodyLarge=type(15,400),bodyMedium=type(15,400),bodySmall=type(13,400),labelLarge=type(15,500),labelMedium=type(13,500),labelSmall=type(12,500))
}

