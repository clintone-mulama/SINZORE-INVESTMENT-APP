package com.example.authentication

import androidx.compose.animation.core.*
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
import androidx.compose.ui.draw.scale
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
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.CustomPrimaryButton
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.sculptedHeroSlab
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.OnSoftCoralContainer
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer

@OptIn(ExperimentalMaterial3Api::class)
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

    val infiniteTransition = rememberInfiniteTransition(label = "logo_anim")
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_scale"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MidnightBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
        ) {
            ClassicalBankUpperBackdrop(
                height = 240.dp,
                imageAlpha = 0.56f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .verticalScroll(scrollState)
                    .testTag("login_screen_root")
            ) {
                // 1. Brand Header with Animated Sculpted Glass Logo Emblem
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .scale(logoScale)
                        .sculptedHeroSlab(
                            cornerRadius = 24.dp,
                            containerColor = FintechBlueContainer,
                            borderColor = InstitutionalGoldBorder,
                            elevation = 10.dp
                        )
                ) {
                    Text(
                        text = "$",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = InstitutionalGold,
                            fontSize = 38.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "SINZORE INVESTMENTS",
                    style = MaterialTheme.typography.labelLarge.copy(
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold,
                        color = FintechBlue
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Secure Portfolio Access",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Normal,
                        color = SecondaryText
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(36.dp))

                // 2. Input Fields Glass Slab Panel
                GlassSlabCard(
                    containerColor = SurfaceContainer,
                    borderColor = SubtleGoldBorder,
                    cornerRadius = 20.dp,
                    elevation = 8.dp,
                    leftAccentColor = InstitutionalGold,
                    leftAccentWidth = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (uiState.error != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SoftCoralContainer)
                                .border(1.dp, SoftCoral.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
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
                        shape = RoundedCornerShape(12.dp),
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
                        shape = RoundedCornerShape(12.dp),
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
                                    checkedColor = FintechBlue,
                                    uncheckedColor = GlassBorder
                                ),
                                modifier = Modifier.testTag("remember_me_checkbox")
                            )
                            Text(
                                text = "Remember Me",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SecondaryText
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
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = FintechBlue
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    CustomPrimaryButton(
                        text = "Secure Log In",
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.login(onLoginSuccess)
                        },
                        isLoading = uiState.isLoading,
                        testTag = "auth_login_button"
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "New to Sinzore?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
                )
                TextButton(
                    onClick = onNavigateToRegister,
                    modifier = Modifier.testTag("navigate_to_register_button")
                ) {
                    Text(
                        text = "Create Account",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = FintechBlue
                        )
                    )
                }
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
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Enter your registered email address and we'll send a password recovery link.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                if (uiState.resetEmailSent) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(FintechBlueContainer)
                            .border(1.dp, HeroBlueBorder, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "Reset email sent successfully! Please check your inbox.",
                            color = OnFintechBlueContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (uiState.resetEmailError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SoftCoralContainer)
                            .border(1.dp, SoftCoral.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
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
                    shape = RoundedCornerShape(12.dp),
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = {
                            showResetDialog = false
                            viewModel.clearMessages()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    GlassPrimaryPillButton(
                        text = "Send Link",
                        onClick = { viewModel.sendPasswordReset() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
