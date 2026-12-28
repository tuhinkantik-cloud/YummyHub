package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.normalizeIndianPhoneNumber
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.auth.startPhoneNumberVerification
import com.example.auth.verifyPhoneOtpCode
import com.example.data.AppRole
import com.example.data.KhowaiBitesRepository.Companion.OWNER_ADMIN_EMAIL
import com.example.ui.components.AiAssistantBottomSheet
import com.example.ui.components.LoginHelpBottomSheet
import com.google.firebase.Firebase
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(
    onAuthSuccess: (AppRole?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isGoogleLoading by remember { mutableStateOf(false) }
    var isPhoneLoading by remember { mutableStateOf(false) }
    var isAdminLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var adminError by remember { mutableStateOf<String?>(null) }

    // Phone OTP state
    var phoneInput by remember { mutableStateOf("") }
    var verifiedPhoneDisplay by remember { mutableStateOf<String?>(null) }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var otpInput by remember { mutableStateOf("") }
    var resendSecondsLeft by remember { mutableIntStateOf(0) }
    var showHelpSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }

    val anyLoading = isGoogleLoading || isPhoneLoading || isAdminLoading
    val isOtpStep = verificationId != null

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { onAuthSuccess(null) },
            onUnauthenticated = { /* Stay on sign-in screen */ }
        )
    }

    LaunchedEffect(resendSecondsLeft) {
        if (resendSecondsLeft > 0) {
            delay(1000L)
            resendSecondsLeft -= 1
        }
    }

    fun triggerSendOtp(isResend: Boolean) {
        val targetPhone = if (isResend && verifiedPhoneDisplay != null) {
            verifiedPhoneDisplay
        } else {
            normalizeIndianPhoneNumber(phoneInput)
        }
        if (targetPhone == null) {
            errorMessage = "Please enter a valid 10-digit mobile number."
            return
        }
        errorMessage = null
        isPhoneLoading = true
        startPhoneNumberVerification(
            context = context,
            phoneNumber = targetPhone,
            scope = scope,
            resendToken = if (isResend) resendToken else null,
            onCodeSent = { vId, token ->
                isPhoneLoading = false
                verifiedPhoneDisplay = targetPhone
                verificationId = vId
                resendToken = token
                otpInput = ""
                resendSecondsLeft = 60
            },
            onAutoVerified = {
                isPhoneLoading = false
                onAuthSuccess(null)
            },
            onError = { msg ->
                isPhoneLoading = false
                errorMessage = msg
            }
        )
    }

    fun triggerVerifyOtp() {
        val vId = verificationId ?: return
        errorMessage = null
        isPhoneLoading = true
        verifyPhoneOtpCode(
            verificationId = vId,
            otpCode = otpInput,
            scope = scope,
            onAuthSuccess = {
                isPhoneLoading = false
                onAuthSuccess(null)
            },
            onAuthError = { msg ->
                isPhoneLoading = false
                errorMessage = msg
            }
        )
    }

    fun triggerAdminGoogleSignIn() {
        adminError = null
        isAdminLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                val user = Firebase.auth.currentUser
                val isAuthorized = user != null &&
                    user.isEmailVerified &&
                    user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
                if (isAuthorized) {
                    isAdminLoading = false
                    showAdminDialog = false
                    onAuthSuccess(AppRole.ADMIN)
                } else {
                    signOutUser(credentialManager, scope) {
                        isAdminLoading = false
                        adminError = "Access denied. Only the verified Admin ID can open Admin Panel."
                    }
                }
            },
            onAuthError = { msg ->
                isAdminLoading = false
                adminError = msg
            },
            onAuthCancelled = {
                isAdminLoading = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Food Art Banner with Gradient Scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
            ) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_hero_biryani)
                } else null

                AsyncImage(
                    model = R.drawable.img_hero_biryani,
                    contentDescription = "Hot aromatic biryani delivered across Khowai district",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.1f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                )
                // Service Town Pill at top-left
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = Color(0xFFFFBE4D),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Khowai • Kalyanpur • Teliamura",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }

                // Top-right Controls: Help + discreet hidden Admin lock icon
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = { showHelpSheet = true },
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("auth_help_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = "Help and support for login problems",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Help",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                    // Discreet Admin-only entry icon tucked quietly in the top-right corner
                    IconButton(
                        onClick = {
                            adminError = null
                            showAdminDialog = true
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.30f))
                            .testTag("hidden_admin_login_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Admin login",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Brand Emblem
                val logoPreview = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.ic_yummyhub_logo)
                } else null
                Surface(
                    shape = CircleShape,
                    color = Color.Black,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(84.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.ic_yummyhub_logo,
                        contentDescription = "YummyHub logo",
                        placeholder = logoPreview,
                        error = logoPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "YummyHub",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Login with Phone OTP or Gmail ID. Choose Customer, Restaurant, or Rider after sign-in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(16.dp))

                // Feature highlights
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FeatureHighlightTile(
                        icon = Icons.Rounded.Payments,
                        label = "UPI & Card",
                        modifier = Modifier.weight(1f)
                    )
                    FeatureHighlightTile(
                        icon = Icons.Rounded.Storefront,
                        label = "Partner Sync",
                        modifier = Modifier.weight(1f)
                    )
                    FeatureHighlightTile(
                        icon = Icons.Rounded.DeliveryDining,
                        label = "Live GPS",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(18.dp))

                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Direct Login Card: Phone OTP + Gmail / Google ID
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedContent(
                            targetState = isOtpStep,
                            label = "phone_auth_step"
                        ) { showOtpInput ->
                            if (!showOtpInput) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Login with Phone Number",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = phoneInput,
                                        onValueChange = { next ->
                                            val filtered = next.filter { it.isDigit() || it == '+' }.take(13)
                                            phoneInput = filtered
                                            if (errorMessage != null) errorMessage = null
                                        },
                                        label = { Text("Mobile number") },
                                        placeholder = { Text("10-digit number") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.PhoneAndroid,
                                                contentDescription = null
                                            )
                                        },
                                        prefix = {
                                            if (!phoneInput.startsWith("+")) {
                                                Text("+91 ", fontWeight = FontWeight.SemiBold)
                                            }
                                        },
                                        singleLine = true,
                                        enabled = !anyLoading,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { triggerSendOtp(isResend = false) }
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("phone_number_input")
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { triggerSendOtp(isResend = false) },
                                        enabled = !anyLoading && phoneInput.isNotBlank(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("send_otp_button")
                                    ) {
                                        if (isPhoneLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.5.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text("Sending OTP...", style = MaterialTheme.typography.labelLarge)
                                        } else {
                                            Text("Send OTP", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Enter 6-digit OTP",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Sent to ${verifiedPhoneDisplay ?: phoneInput}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                verificationId = null
                                                otpInput = ""
                                                errorMessage = null
                                            },
                                            enabled = !anyLoading,
                                            modifier = Modifier.testTag("change_phone_button")
                                        ) {
                                            Text("Change")
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = otpInput,
                                        onValueChange = { next ->
                                            otpInput = next.filter { it.isDigit() }.take(6)
                                            if (errorMessage != null) errorMessage = null
                                        },
                                        label = { Text("OTP Code") },
                                        placeholder = { Text("6-digit SMS code") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Sms,
                                                contentDescription = null
                                            )
                                        },
                                        singleLine = true,
                                        enabled = !anyLoading,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.NumberPassword,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { triggerVerifyOtp() }
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("otp_code_input")
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { triggerVerifyOtp() },
                                        enabled = !anyLoading && otpInput.length == 6,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("verify_otp_button")
                                    ) {
                                        if (isPhoneLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.5.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text("Verifying...", style = MaterialTheme.typography.labelLarge)
                                        } else {
                                            Text("Verify & Continue", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(
                                        onClick = { triggerSendOtp(isResend = true) },
                                        enabled = !anyLoading && resendSecondsLeft == 0,
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .testTag("resend_otp_button")
                                    ) {
                                        Text(
                                            if (resendSecondsLeft > 0) "Resend OTP in ${resendSecondsLeft}s"
                                            else "Resend OTP"
                                        )
                                    }
                                }
                            }
                        }

                        // OR Divider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f))
                            Text(
                                text = "OR",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f))
                        }

                        // Direct Gmail / Google ID Sign-In Button
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                isGoogleLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = {
                                        isGoogleLoading = false
                                        onAuthSuccess(null)
                                    },
                                    onAuthError = { msg ->
                                        isGoogleLoading = false
                                        errorMessage = msg
                                    },
                                    onAuthCancelled = {
                                        isGoogleLoading = false
                                    }
                                )
                            },
                            enabled = !anyLoading,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button")
                        ) {
                            if (isGoogleLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Signing in...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "G",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Continue with Gmail / Google ID",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showAiSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_ai_assistant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Open AI Assistant",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "AI Assistant",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { showHelpSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_help_footer_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = "Need help signing in",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Need Help",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        if (showAdminDialog) {
            AlertDialog(
                onDismissRequest = { if (!isAdminLoading) showAdminDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("Restricted Admin Access") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "This panel can only be opened with the verified owner Admin Google ID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (adminError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = adminError.orEmpty(),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { triggerAdminGoogleSignIn() },
                        enabled = !isAdminLoading,
                        modifier = Modifier.testTag("confirm_admin_google_login")
                    ) {
                        if (isAdminLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Verifying...")
                        } else {
                            Text("Sign in with Admin ID")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showAdminDialog = false },
                        enabled = !isAdminLoading
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showHelpSheet) {
            LoginHelpBottomSheet(
                onDismiss = { showHelpSheet = false },
                onOpenAiAssistant = { showAiSheet = true }
            )
        }

        if (showAiSheet) {
            AiAssistantBottomSheet(onDismiss = { showAiSheet = false })
        }
    }
}

@Composable
private fun FeatureHighlightTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
