package com.example.treasury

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
fun TreasuryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = InstitutionalBgMain,
        topBar = {
            InstitutionalTopAppBar(
                title = "Treasury Vault",
                subtitle = "Reserves, dividends & capital assets",
                onBack = onBack,
                backTestTag = "treasury_back_button"
            )
        },
        modifier = modifier.testTag("treasury_screen_root")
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
                title = "Treasury Reserves & Balance Sheet",
                accentColor = InstitutionalGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            LoanSummaryCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Track bank interest dividends, cash reserves, and liquid assets representing investment group capital.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InstitutionalTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = "Generate Equity Statement",
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("equity_statement_button")
            )
        }
    }
}
