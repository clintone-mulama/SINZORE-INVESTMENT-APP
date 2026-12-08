package com.example.treasury

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreasuryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column(modifier = Modifier.background(SurfaceContainerLow)) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Treasury Vault",
                            color = PrimaryText,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("treasury_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go Back",
                                tint = PrimaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SurfaceContainerLow,
                        titleContentColor = PrimaryText,
                        navigationIconContentColor = PrimaryText
                    )
                )
                HorizontalDivider(color = GlassBorder)
            }
        },
        modifier = modifier.testTag("treasury_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 190.dp,
                imageAlpha = 0.36f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 20.dp)
            ) {
                GlassSlabCard(
                    containerColor = SurfaceContainer,
                    borderColor = InstitutionalGoldBorder,
                    leftAccentColor = InstitutionalGold,
                    leftAccentWidth = 5.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "TREASURY RESERVES & BALANCE SHEET",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = FintechBlue
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Track bank interest dividends, cash reserves, and liquid assets representing investment group capital.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = SecondaryText
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                GlassPrimaryPillButton(
                    text = "Generate Equity Statement",
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("equity_statement_button")
                )
            }
        }
    }
}
