package com.vatt.gpc.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember;import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vatt.gpc.R
import com.vatt.gpc.core.i18n.LanguagePreferences
import com.vatt.gpc.core.i18n.SupportedLanguage
import com.vatt.gpc.ui.theme.VattBackground
import com.vatt.gpc.ui.theme.VattCard
import com.vatt.gpc.ui.theme.VattPrimary
import com.vatt.gpc.ui.theme.VattSecondary
import com.vatt.gpc.ui.theme.VattTextPrimary
import com.vatt.gpc.ui.theme.VattTextSecondary

@Composable
fun LanguageSelectorScreen(
    onBack: () -> Unit,
    onLanguageSelected: (SupportedLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember(context) { LanguagePreferences(context.applicationContext) }
    var selectedLanguage by rememberSaveable {
        mutableStateOf(preferences.getLanguage())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VattBackground)
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← " + stringResource(R.string.common_back), color = VattSecondary)
        }
        Text(
            text = stringResource(R.string.language_select),
            color = VattTextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.settings_language_description),
            color = VattTextSecondary,
            fontSize = 15.sp
        )
        Text(
            text = stringResource(R.string.language_current, selectedLanguage.nativeName),
            color = VattSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))

        SupportedLanguage.all().forEach { language ->
            val isSelected = language == selectedLanguage
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        preferences.setLanguage(language)
                        selectedLanguage = language
                        onLanguageSelected(language)
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) VattPrimary else VattCard
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = language.nativeName,
                            color = VattTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = language.localeTag +
                                if (language.isRtl) " • RTL" else "",
                            color = if (isSelected) VattTextPrimary else VattTextSecondary,
                            fontSize = 14.sp
                        )
                        Text(
                            text = stringResource(R.string.auto_edit_asr_language) + ": " +
                                (language.asrPackId
                                    ?: stringResource(R.string.ai_studio_model_not_installed)),
                            color = if (isSelected) VattTextPrimary else VattTextSecondary,
                            fontSize = 13.sp
                        )
                        if (language.isRtl) {
                            Text(
                                text = stringResource(R.string.language_rtl_note),
                                color = if (isSelected) VattTextPrimary else VattTextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                    Text(
                        text = if (isSelected) "✓" else "›",
                        color = VattTextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
