package com.example.authentication

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.ArchitecturalBackground
import com.example.common.components.FinancialIconType
import com.example.common.components.PrimaryButton
import com.example.common.components.ProfessionalFinancialIcon
import com.example.common.components.SecondaryButton
import com.example.common.components.SuccessBanner
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalCoralContainer
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.OnSoftCoralContainer

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }

    ArchitecturalBackground(
        headerHeight = 250.dp,
        scrimAlpha = 0.25f,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .testTag("login_screen_root")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(InstitutionalCardPrimary)
                    .border(1.dp, InstitutionalBorderStrong, RoundedCornerShape(18.dp))
            ) {
                ProfessionalFinancialIcon(
                    type = FinancialIconType.BANK_GOLD,
                    contentDescription = "Sinzore Investment Emblem",
                    size = 38.dp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "SINZORE INVESTMENT",
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 2.6.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InstitutionalGold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Secure Institutional Portfolio Access",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                color = InstitutionalTextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InstitutionalRadius.heroCard))
                    .background(InstitutionalCardPrimary)
                    .border(1.dp, InstitutionalBorderStrong, RoundedCornerShape(InstitutionalRadius.heroCard))
                    .padding(20.dp)
            ) {
                if (uiState.error != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(InstitutionalRadius.input))
                            .background(InstitutionalCoralContainer)
                            .border(1.dp, InstitutionalCoral.copy(alpha = 0.5f), RoundedCornerShape(InstitutionalRadius.input))
                            .testTag("login_error_card")
                    ) {
                        Text(
                            text = uiState.error ?: "",
                            color = OnSoftCoralContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.email,
                    onValueChange = { viewModel.onEmailChange(it) },
                    label = { Text("Email Address") },
                    placeholder = { Text("name@example.com") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = "Email address icon"
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    shape = RoundedCornerShape(InstitutionalRadius.input),
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_email_input")
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = uiState.password,
                    onValueChange = { viewModel.onPasswordChange(it) },
                    label = { Text("Password") },
                    placeholder = { Text("Enter your secure password") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Password icon"
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { viewModel.togglePasswordVisibility() },
                            modifier = Modifier.testTag("password_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (uiState.isPasswordVisible) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (uiState.isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            viewModel.login(onLoginSuccess)
                        }
                    ),
                    shape = RoundedCornerShape(InstitutionalRadius.input),
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { viewModel.toggleRememberMe() }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = uiState.rememberMe,
                            onCheckedChange = { viewModel.toggleRememberMe() },
                            colors = CheckboxDefaults.colors(
                                checkedColor = InstitutionalBlue,
                                uncheckedColor = InstitutionalBorderStrong
                            ),
                            modifier = Modifier.testTag("remember_me_checkbox")
                        )
                        Text(
                            text = "Remember Me",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InstitutionalTextSecondary
                        )
                    }

                    TextButton(
                        onClick = {
                            resetEmailInput = uiState.email
                            showResetDialog = true
                        },
                        modifier = Modifier.testTag("forgot_password_button")
                    ) {
                        Text(
                            text = "Forgot Password?",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = InstitutionalBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                PrimaryButton(
                    text = "Secure Log In",
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.login(onLoginSuccess)
                    },
                    isLoading = uiState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_login_button")
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "New to Sinzore?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InstitutionalTextSecondary
                )
                TextButton(
                    onClick = onNavigateToRegister,
                    modifier = Modifier.testTag("navigate_to_register_button")
                ) {
                    Text(
                        text = "Create Account",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalBlue
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AnimatedGlassDialog(
            onDismissRequest = {
                showResetDialog = false
                viewModel.clearMessages()
            }
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Reset Password",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = InstitutionalTextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Enter your registered email address and we'll send a password recovery link.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InstitutionalTextSecondary,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                if (uiState.resetEmailSent) {
                    SuccessBanner(
                        message = "Reset email sent successfully! Please check your inbox.",
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

                if (uiState.resetEmailError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(InstitutionalRadius.input))
                            .background(InstitutionalCoralContainer)
                            .border(1.dp, InstitutionalCoral.copy(alpha = 0.5f), RoundedCornerShape(InstitutionalRadius.input))
                    ) {
                        Text(
                            text = uiState.resetEmailError ?: "",
                            color = OnSoftCoralContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = resetEmailInput,
                    onValueChange = {
                        resetEmailInput = it
                        viewModel.onEmailChange(it)
                    },
                    label = { Text("Email Address") },
                    placeholder = { Text("name@example.com") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = "Email icon") },
                    singleLine = true,
                    shape = RoundedCornerShape(InstitutionalRadius.input),
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = {
                            showResetDialog = false
                            viewModel.clearMessages()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = "Send Link",
                        onClick = { viewModel.sendPasswordReset() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
