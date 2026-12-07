package com.example.payments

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
fun PaymentsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = InstitutionalBgMain,
        topBar = {
            InstitutionalTopAppBar(
                title = "Repayments",
                subtitle = "Amortization & local receipt matching",
                onBack = onBack,
                backTestTag = "payments_back_button"
            )
        },
        modifier = modifier.testTag("payments_screen_root")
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
                title = "Repayment Submissions",
                accentColor = InstitutionalGold
            )
            Spacer(modifier = Modifier.height(12.dp))
            LoanSummaryCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Track active amortization sheets and match local transactions securely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InstitutionalTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = "Record Payment Receipt",
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("record_payment_button")
            )
        }
    }
}
