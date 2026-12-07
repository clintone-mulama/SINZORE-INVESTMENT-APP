package com.example.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.SurfaceContainerHighest

@Composable
fun LoadingScreen(
    message: String = "Securing connection...",
    modifier: Modifier = Modifier
) {
    ArchitecturalBackground(
        modifier = modifier.testTag("loading_screen_root"),
        scrimAlpha = 0.35f
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(24.dp)
            ) {
                ProfessionalFinancialIcon(
                    type = FinancialIconType.BANK_GOLD,
                    contentDescription = "Sinzore Investment",
                    modifier = Modifier.testTag("loading_screen_pulse"),
                    size = 44.dp
                )
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "SINZORE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.Bold,
                        color = InstitutionalGold
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("loading_screen_brand_prefix")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "SONS AND DAUGHTERS INVESTMENT",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        color = InstitutionalTextPrimary
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .testTag("loading_screen_brand_title")
                )

                Spacer(modifier = Modifier.height(22.dp))

                CircularProgressIndicator(
                    color = InstitutionalBlue,
                    trackColor = SurfaceContainerHighest,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .width(28.dp)
                        .height(28.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = InstitutionalTextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("loading_screen_message")
                )
            }
        }
    }
}
