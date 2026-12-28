package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.data.AppRole
import com.example.data.KhowaiBitesRepository.Companion.OWNER_ADMIN_EMAIL
import com.example.ui.components.FoodAsyncImage
import com.example.ui.theme.CardamomContainer
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.SaffronAmber
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun RoleSelectionScreen(
    displayName: String,
    contactLabel: String,
    isOwnerAdmin: Boolean,
    onSelectRole: (AppRole) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showAdminPrompt by remember { mutableStateOf(false) }
    var isVerifyingAdmin by remember { mutableStateOf(false) }
    var adminError by remember { mutableStateOf<String?>(null) }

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
        ) {
            // Top bar with discreet hidden Admin icon + Logout
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        FoodAsyncImage(
                            resId = R.drawable.ic_yummyhub_logo,
                            contentDescription = "YummyHub logo",
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "YummyHub",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = contactLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Discreet Admin icon tucked quietly at top-right (Admin ID only)
                        IconButton(
                            onClick = {
                                if (isOwnerAdmin) {
                                    onSelectRole(AppRole.ADMIN)
                                } else {
                                    adminError = null
                                    showAdminPrompt = true
                                }
                            },
                            modifier = Modifier.testTag("role_picker_admin_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Admin panel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = if (isOwnerAdmin) 0.9f else 0.35f
                                ),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onLogout,
                            modifier = Modifier.testTag("role_picker_logout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Logout",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Centered Role Cards (Customer, Restaurant, Rider)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Welcome, ${displayName.substringBefore(" ").ifBlank { "there" }}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Choose how you want to continue in YummyHub:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(4.dp))

                    RoleChoiceCard(
                        title = "Customer",
                        subtitle = "Order fresh local food, pay via UPI/Card/COD & track live GPS",
                        icon = Icons.Rounded.Person,
                        accent = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        testTag = "choose_role_customer",
                        onClick = { onSelectRole(AppRole.CUSTOMER) }
                    )

                    RoleChoiceCard(
                        title = "Restaurant Partner",
                        subtitle = "Receive incoming orders, monitor live sales & withdraw from wallet (UPI / Bank)",
                        icon = Icons.Rounded.Storefront,
                        accent = SaffronAmber,
                        containerColor = SaffronAmber.copy(alpha = 0.14f),
                        testTag = "choose_role_restaurant",
                        onClick = { onSelectRole(AppRole.RESTAURANT) }
                    )

                    RoleChoiceCard(
                        title = "Delivery Rider",
                        subtitle = "Get auto-allotted pickups, share live GPS & withdraw earnings via UPI",
                        icon = Icons.Rounded.DeliveryDining,
                        accent = CardamomGreen,
                        containerColor = CardamomContainer,
                        testTag = "choose_role_rider",
                        onClick = { onSelectRole(AppRole.RIDER) }
                    )
                }
            }
        }

        if (showAdminPrompt) {
            AlertDialog(
                onDismissRequest = { if (!isVerifyingAdmin) showAdminPrompt = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = InfoBlue
                    )
                },
                title = { Text("Admin ID Required") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Admin Control Tower can only be opened using the verified owner Google ID.",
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
                        onClick = {
                            adminError = null
                            isVerifyingAdmin = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    val user = Firebase.auth.currentUser
                                    val ok = user != null &&
                                        user.isEmailVerified &&
                                        user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
                                    if (ok) {
                                        isVerifyingAdmin = false
                                        showAdminPrompt = false
                                        onSelectRole(AppRole.ADMIN)
                                    } else {
                                        signOutUser(credentialManager, scope) {
                                            isVerifyingAdmin = false
                                            adminError = "Access denied. Only verified Admin ID can sign in here."
                                        }
                                    }
                                },
                                onAuthError = { msg ->
                                    isVerifyingAdmin = false
                                    adminError = msg
                                },
                                onAuthCancelled = {
                                    isVerifyingAdmin = false
                                }
                            )
                        },
                        enabled = !isVerifyingAdmin,
                        modifier = Modifier.testTag("role_picker_admin_signin_confirm")
                    ) {
                        if (isVerifyingAdmin) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Verifying...")
                        } else {
                            Text("Login with Admin ID")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showAdminPrompt = false },
                        enabled = !isVerifyingAdmin
                    ) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@Composable
private fun RoleChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
