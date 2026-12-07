package com.example.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.LoanSummaryCard
import com.example.common.components.PrimaryButton
import com.example.common.components.SectionHeader
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalTextSecondary

@Composable
fun AdminScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = InstitutionalBgMain,
        topBar = {
            InstitutionalTopAppBar(
                title = "System Administration",
                subtitle = "Thresholds, dividends & governance",
                onBack = onBack,
                backTestTag = "admin_back_button"
            )
        },
        modifier = modifier.testTag("admin_screen_root")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            SectionHeader(
                title = "Administrative Control Panels",
                accentColor = InstitutionalGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            LoanSummaryCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Configure dividend calculation thresholds, interest percentage, and manage active group credentials.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InstitutionalTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = "Backup System Config",
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_system_button")
            )
        }
    }
}
