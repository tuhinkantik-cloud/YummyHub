package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.data.PayoutMethod
import com.example.data.PayoutStatus
import com.example.data.RestaurantPayoutDoc
import com.example.data.calculateAdminCommissionPaise
import com.example.data.formatPaiseInr
import com.example.data.isValidBankAccount
import com.example.data.isValidIfsc
import com.example.data.isValidUpiId
import com.example.data.restaurantOrderSalePaise
import com.example.ui.theme.CardamomContainer
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.SaffronAmber

@Composable
fun RestaurantWalletCard(
    restaurantId: String,
    restaurantName: String,
    orders: List<FoodOrder>,
    payouts: List<RestaurantPayoutDoc>,
    savedUpiId: String?,
    savedAccountHolder: String?,
    savedBankAccount: String?,
    savedBankIfsc: String?,
    isBusy: Boolean,
    onSaveUpi: (String) -> Unit,
    onSaveBank: (holder: String, account: String, ifsc: String) -> Unit,
    onRequestWithdrawal: (
        restaurantId: String,
        restaurantName: String,
        method: PayoutMethod,
        upiId: String?,
        accountHolder: String?,
        bankAccount: String?,
        bankIfsc: String?,
        grossAmountPaise: Long,
        deliveredCount: Int
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMethod by remember {
        mutableStateOf(
            if (savedUpiId.isNullOrBlank() && !savedBankAccount.isNullOrBlank()) PayoutMethod.BANK
            else PayoutMethod.UPI
        )
    }
    var upiInput by remember { mutableStateOf(savedUpiId.orEmpty()) }
    var holderInput by remember { mutableStateOf(savedAccountHolder.orEmpty()) }
    var accountInput by remember { mutableStateOf(savedBankAccount.orEmpty()) }
    var ifscInput by remember { mutableStateOf(savedBankIfsc.orEmpty()) }
    var showWithdrawDialog by remember { mutableStateOf(false) }

    LaunchedEffect(savedUpiId, savedAccountHolder, savedBankAccount, savedBankIfsc) {
        if (!savedUpiId.isNullOrBlank() && upiInput.isBlank()) upiInput = savedUpiId
        if (!savedAccountHolder.isNullOrBlank() && holderInput.isBlank()) holderInput = savedAccountHolder
        if (!savedBankAccount.isNullOrBlank() && accountInput.isBlank()) accountInput = savedBankAccount
        if (!savedBankIfsc.isNullOrBlank() && ifscInput.isBlank()) ifscInput = savedBankIfsc
    }

    val liveOrders = orders.filter {
        it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.REJECTED
    }
    val livePipelinePaise = liveOrders.sumOf { restaurantOrderSalePaise(it.subtotalInr) }

    val deliveredOrders = orders.filter { it.statusEnum == OrderStatus.DELIVERED }
    val deliveredCount = deliveredOrders.size
    val deliveredGrossPaise = deliveredOrders.sumOf { restaurantOrderSalePaise(it.subtotalInr) }
    val totalCommissionPaise = calculateAdminCommissionPaise(deliveredGrossPaise)
    val netReceivedLifetimePaise = (deliveredGrossPaise - totalCommissionPaise).coerceAtLeast(0L)

    val reservedGrossPaise = payouts
        .filter { it.statusEnum != PayoutStatus.REJECTED }
        .sumOf { it.grossAmountPaise }
    val availableGrossPaise = (deliveredGrossPaise - reservedGrossPaise).coerceAtLeast(0L)
    val availableCommissionPaise = calculateAdminCommissionPaise(availableGrossPaise)
    val availableNetPaise = (availableGrossPaise - availableCommissionPaise).coerceAtLeast(0L)
    val totalPaidOutNetPaise = payouts
        .filter { it.statusEnum == PayoutStatus.PAID }
        .sumOf { it.netAmountPaise }

    val destinationValid = if (selectedMethod == PayoutMethod.UPI) {
        isValidUpiId(upiInput)
    } else {
        holderInput.trim().length >= 2 && isValidBankAccount(accountInput) && isValidIfsc(ifscInput)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("restaurant_wallet_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CardamomContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Restaurant wallet",
                            tint = CardamomGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Restaurant Wallet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "$deliveredCount delivered • 2% overall commission",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatPaiseInr(availableNetPaise),
                        style = MaterialTheme.typography.titleLarge,
                        color = CardamomGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Available",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Order Pipeline Sale Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = InfoBlue.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = InfoBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Live Orders Sale (${liveOrders.size} active)",
                                style = MaterialTheme.typography.labelMedium,
                                color = InfoBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Credits to wallet once delivered",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = formatPaiseInr(livePipelinePaise),
                        style = MaterialTheme.typography.titleMedium,
                        color = InfoBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Delivered Sales / Commission / Received Breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RestaurantWalletStat("Gross Sales", formatPaiseInr(deliveredGrossPaise), InfoBlue, Modifier.weight(1f))
                RestaurantWalletStat("2% Admin Fee", formatPaiseInr(totalCommissionPaise), SaffronAmber, Modifier.weight(1f))
                RestaurantWalletStat("Withdrawn", formatPaiseInr(totalPaidOutNetPaise), CardamomGreen, Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Payout Method Selector (UPI or Bank Account)
            Text("Withdrawal Method", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PayoutMethod.entries.forEach { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        label = { Text(method.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (method == PayoutMethod.UPI) Icons.Rounded.Storefront else Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CardamomGreen,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("rest_payout_method_${method.name.lowercase()}")
                    )
                }
            }

            if (selectedMethod == PayoutMethod.UPI) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = upiInput,
                        onValueChange = { upiInput = it.trim().take(80) },
                        label = { Text("Restaurant UPI ID") },
                        placeholder = { Text("kitchen@okaxis") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restaurant_upi_input")
                    )
                    OutlinedButton(
                        onClick = { onSaveUpi(upiInput) },
                        enabled = upiInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("restaurant_save_upi_button")
                    ) {
                        Text("Save")
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = holderInput,
                        onValueChange = { holderInput = it.take(80) },
                        label = { Text("Account Holder Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restaurant_bank_holder_input")
                    )
                    OutlinedTextField(
                        value = accountInput,
                        onValueChange = { next -> accountInput = next.filter { it.isDigit() }.take(18) },
                        label = { Text("Bank Account Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restaurant_bank_account_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = ifscInput,
                            onValueChange = { ifscInput = it.trim().uppercase().take(11) },
                            label = { Text("IFSC Code") },
                            placeholder = { Text("SBIN0001234") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restaurant_bank_ifsc_input")
                        )
                        OutlinedButton(
                            onClick = { onSaveBank(holderInput, accountInput, ifscInput) },
                            enabled = holderInput.isNotBlank() && accountInput.isNotBlank() && ifscInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("restaurant_save_bank_button")
                        ) {
                            Text("Save")
                        }
                    }
                }
            }

            // Withdraw Button
            Button(
                onClick = { showWithdrawDialog = true },
                enabled = !isBusy && availableGrossPaise >= 100L && destinationValid,
                colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("restaurant_withdraw_button")
            ) {
                Icon(Icons.Rounded.AccountBalance, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !destinationValid && selectedMethod == PayoutMethod.UPI -> "Add Valid UPI ID to Withdraw"
                        !destinationValid -> "Add Valid Bank Account & IFSC"
                        availableGrossPaise < 100L -> "Deliver Orders to Withdraw"
                        else -> "Withdraw ${formatPaiseInr(availableNetPaise)} via ${selectedMethod.name}"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "Net received lifetime: ${formatPaiseInr(netReceivedLifetimePaise)} (2% auto-reserved for Admin wallet).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Recent Withdrawals
            if (payouts.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Recent Withdrawals", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                payouts.take(5).forEach { payout ->
                    RestaurantPayoutRow(payout = payout)
                }
            }
        }
    }

    if (showWithdrawDialog) {
        val maxRupees = (availableGrossPaise / 100L).toInt().coerceAtLeast(1)
        var amountInput by remember { mutableStateOf(maxRupees.toString()) }
        val parsedRupees = amountInput.toLongOrNull() ?: 0L
        val requestedGrossPaise = (parsedRupees * 100L).coerceAtMost(availableGrossPaise)
        val commPaise = calculateAdminCommissionPaise(requestedGrossPaise)
        val netPaise = (requestedGrossPaise - commPaise).coerceAtLeast(0L)
        val validAmount = requestedGrossPaise in 100L..availableGrossPaise

        val summaryDest = if (selectedMethod == PayoutMethod.UPI) {
            "UPI: $upiInput"
        } else {
            "A/C ****${accountInput.takeLast(4)} ($ifscInput) • $holderInput"
        }

        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Withdraw Restaurant Earnings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(summaryDest, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { next -> amountInput = next.filter { it.isDigit() }.take(6) },
                        label = { Text("Gross Sales Amount (₹)") },
                        supportingText = { Text("Max available: ${formatPaiseInr(availableGrossPaise)}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restaurant_withdraw_amount_input")
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DialogBreakdownRow("Gross Withdrawal", formatPaiseInr(requestedGrossPaise))
                            DialogBreakdownRow("2% Admin Commission", "- ${formatPaiseInr(commPaise)}", SaffronAmber)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DialogBreakdownRow("Net Payout Transfer", formatPaiseInr(netPaise), CardamomGreen, bold = true)
                        }
                    }
                    Text(
                        text = "Submits a verified withdrawal request to Admin Control Tower. You'll see the UTR reference once transferred.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestWithdrawal(
                            restaurantId.ifBlank { "partner_kitchen" },
                            restaurantName.ifBlank { "Partner Kitchen" },
                            selectedMethod,
                            upiInput.takeIf { selectedMethod == PayoutMethod.UPI },
                            holderInput.takeIf { selectedMethod == PayoutMethod.BANK },
                            accountInput.takeIf { selectedMethod == PayoutMethod.BANK },
                            ifscInput.takeIf { selectedMethod == PayoutMethod.BANK },
                            requestedGrossPaise,
                            deliveredCount
                        )
                        showWithdrawDialog = false
                    },
                    enabled = validAmount && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                    modifier = Modifier.testTag("restaurant_confirm_withdraw_button")
                ) {
                    Text("Request ${formatPaiseInr(netPaise)}")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWithdrawDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun RestaurantWalletStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun DialogBreakdownRow(
    label: String,
    value: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun RestaurantPayoutRow(payout: RestaurantPayoutDoc) {
    val badgeColor = when (payout.statusEnum) {
        PayoutStatus.PAID -> CardamomGreen
        PayoutStatus.PENDING -> SaffronAmber
        PayoutStatus.REJECTED -> MaterialTheme.colorScheme.error
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${formatPaiseInr(payout.netAmountPaise)} → ${payout.destination}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append("${payout.payoutMethodEnum.label} • 2% fee ${formatPaiseInr(payout.commissionPaise)}")
                    if (!payout.utrRef.isNullOrBlank()) append(" • UTR: ${payout.utrRef}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = badgeColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = when (payout.statusEnum) {
                    PayoutStatus.PENDING -> "Pending"
                    PayoutStatus.PAID -> "Paid"
                    PayoutStatus.REJECTED -> "Rejected"
                },
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
