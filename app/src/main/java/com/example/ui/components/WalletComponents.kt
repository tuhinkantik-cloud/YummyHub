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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.data.PayoutStatus
import com.example.data.RiderPayoutDoc
import com.example.data.calculateAdminCommissionPaise
import com.example.data.formatPaiseInr
import com.example.data.isValidUpiId
import com.example.data.riderGrossOrderPayoutPaise
import com.example.ui.theme.CardamomContainer
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.SaffronAmber

@Composable
fun RiderWalletCard(
    deliveredOrders: List<FoodOrder>,
    payouts: List<RiderPayoutDoc>,
    savedUpiId: String?,
    isBusy: Boolean,
    onSaveUpi: (String) -> Unit,
    onRequestWithdrawal: (upiId: String, grossAmountPaise: Long, deliveredCount: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var upiInput by remember { mutableStateOf(savedUpiId.orEmpty()) }
    var showTransferDialog by remember { mutableStateOf(false) }

    LaunchedEffect(savedUpiId) {
        if (!savedUpiId.isNullOrBlank() && upiInput.isBlank()) {
            upiInput = savedUpiId
        }
    }

    val deliveredCount = deliveredOrders.size
    val grossEarnedPaise = deliveredOrders.sumOf { riderGrossOrderPayoutPaise(it.deliveryFeeInr) }
    val totalCommissionPaise = calculateAdminCommissionPaise(grossEarnedPaise)
    val netEarnedPaise = (grossEarnedPaise - totalCommissionPaise).coerceAtLeast(0L)

    val reservedGrossPaise = payouts
        .filter { it.statusEnum != PayoutStatus.REJECTED }
        .sumOf { it.grossAmountPaise }
    val availableGrossPaise = (grossEarnedPaise - reservedGrossPaise).coerceAtLeast(0L)
    val availableCommissionPaise = calculateAdminCommissionPaise(availableGrossPaise)
    val availableNetPaise = (availableGrossPaise - availableCommissionPaise).coerceAtLeast(0L)
    val totalPaidOutNetPaise = payouts
        .filter { it.statusEnum == PayoutStatus.PAID }
        .sumOf { it.netAmountPaise }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("rider_wallet_card")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CardamomContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Rider wallet",
                            tint = CardamomGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Rider Wallet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "$deliveredCount orders delivered • 2% auto commission",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

            // Earnings Breakdown Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WalletMiniStat("Gross Earned", formatPaiseInr(grossEarnedPaise), InfoBlue, Modifier.weight(1f))
                WalletMiniStat("2% Admin Fee", formatPaiseInr(totalCommissionPaise), SaffronAmber, Modifier.weight(1f))
                WalletMiniStat("Paid to Bank", formatPaiseInr(totalPaidOutNetPaise), CardamomGreen, Modifier.weight(1f))
            }

            // UPI Setup Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = upiInput,
                    onValueChange = { upiInput = it.trim().take(80) },
                    label = { Text("Your UPI ID") },
                    placeholder = { Text("name@okaxis") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rider_upi_input")
                )
                OutlinedButton(
                    onClick = { onSaveUpi(upiInput) },
                    enabled = upiInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("rider_save_upi_button")
                ) {
                    Text("Save")
                }
            }

            // Transfer Button
            Button(
                onClick = { showTransferDialog = true },
                enabled = !isBusy && availableGrossPaise >= 100L && isValidUpiId(upiInput),
                colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("rider_withdraw_button")
            ) {
                Icon(Icons.Rounded.AccountBalance, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !isValidUpiId(upiInput) -> "Add Valid UPI ID to Transfer"
                        availableGrossPaise < 100L -> "Complete Deliveries to Withdraw"
                        else -> "Transfer ${formatPaiseInr(availableNetPaise)} to Bank (UPI)"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // Net earned transparency line
            Text(
                text = "Net lifetime earnings: ${formatPaiseInr(netEarnedPaise)} (2% automatically reserved for Admin commission wallet).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Recent Transfer History
            if (payouts.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Recent UPI Transfers", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                payouts.take(5).forEach { payout ->
                    PayoutStatusRow(payout = payout)
                }
            }
        }
    }

    if (showTransferDialog) {
        val maxRupees = (availableGrossPaise / 100L).toInt().coerceAtLeast(1)
        var amountInput by remember { mutableStateOf(maxRupees.toString()) }
        val parsedRupees = amountInput.toLongOrNull() ?: 0L
        val requestedGrossPaise = (parsedRupees * 100L).coerceAtMost(availableGrossPaise)
        val commPaise = calculateAdminCommissionPaise(requestedGrossPaise)
        val netPaise = (requestedGrossPaise - commPaise).coerceAtLeast(0L)
        val validAmount = requestedGrossPaise in 100L..availableGrossPaise

        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer to Bank via UPI") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "UPI ID: $upiInput",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { next ->
                            amountInput = next.filter { it.isDigit() }.take(6)
                        },
                        label = { Text("Gross Earnings Amount (₹)") },
                        supportingText = { Text("Max available: ${formatPaiseInr(availableGrossPaise)}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("withdraw_amount_input")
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
                            BreakdownLine("Gross Withdrawal", formatPaiseInr(requestedGrossPaise))
                            BreakdownLine("2% Admin Commission", "- ${formatPaiseInr(commPaise)}", SaffronAmber)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            BreakdownLine("Net Bank Transfer", formatPaiseInr(netPaise), CardamomGreen, bold = true)
                        }
                    }
                    Text(
                        text = "Submits a UPI payout request to Admin Control Tower. You'll see the UTR reference once paid.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestWithdrawal(upiInput, requestedGrossPaise, deliveredCount)
                        showTransferDialog = false
                    },
                    enabled = validAmount && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                    modifier = Modifier.testTag("confirm_withdraw_button")
                ) {
                    Text("Request ${formatPaiseInr(netPaise)}")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AdminCommissionWalletCard(
    allOrders: List<FoodOrder>,
    allPayouts: List<RiderPayoutDoc>,
    busyOrderId: String?,
    onSettlePayout: (RiderPayoutDoc, PayoutStatus, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var settlingPayout by remember { mutableStateOf<RiderPayoutDoc?>(null) }
    var utrInput by remember { mutableStateOf("") }

    val deliveredWithRider = allOrders.filter {
        it.statusEnum == OrderStatus.DELIVERED && !it.riderId.isNullOrBlank()
    }
    val totalGrossRiderPaise = deliveredWithRider.sumOf { riderGrossOrderPayoutPaise(it.deliveryFeeInr) }
    val autoCommissionPaise = calculateAdminCommissionPaise(totalGrossRiderPaise)
    val settledCommissionPaise = allPayouts
        .filter { it.statusEnum == PayoutStatus.PAID }
        .sumOf { it.commissionPaise }
    val pendingPayouts = allPayouts.filter { it.statusEnum == PayoutStatus.PENDING }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, CardamomGreen.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_commission_wallet_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CardamomContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Savings,
                            contentDescription = "Admin commission wallet",
                            tint = CardamomGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Admin Commission Wallet (2%)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Auto-added from ${deliveredWithRider.size} rider deliveries",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = formatPaiseInr(autoCommissionPaise),
                    style = MaterialTheme.typography.titleLarge,
                    color = CardamomGreen,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WalletMiniStat("Rider Gross", formatPaiseInr(totalGrossRiderPaise), InfoBlue, Modifier.weight(1f))
                WalletMiniStat("2% Accrued", formatPaiseInr(autoCommissionPaise), CardamomGreen, Modifier.weight(1f))
                WalletMiniStat("Settled Fee", formatPaiseInr(settledCommissionPaise), SaffronAmber, Modifier.weight(1f))
            }

            if (pendingPayouts.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Payments, null, tint = SaffronAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Pending Rider UPI Payouts (${pendingPayouts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                pendingPayouts.forEach { payout ->
                    val busy = busyOrderId == payout.id
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(payout.riderName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "UPI: ${payout.upiId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Pay ${formatPaiseInr(payout.netAmountPaise)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = CardamomGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "2% Fee: ${formatPaiseInr(payout.commissionPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SaffronAmber
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSettlePayout(payout, PayoutStatus.REJECTED, null) },
                                    enabled = !busy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reject")
                                }
                                Button(
                                    onClick = {
                                        utrInput = ""
                                        settlingPayout = payout
                                    },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("admin_mark_paid_${payout.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Paid")
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No pending rider UPI payout requests right now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val target = settlingPayout
    if (target != null) {
        AlertDialog(
            onDismissRequest = { settlingPayout = null },
            title = { Text("Confirm UPI Payout Paid") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transfer ${formatPaiseInr(target.netAmountPaise)} to ${target.riderName} (${target.upiId}) via your UPI app, then enter UTR ref below.")
                    Text(
                        "2% Commission (${formatPaiseInr(target.commissionPaise)}) stays in Admin Wallet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CardamomGreen
                    )
                    OutlinedTextField(
                        value = utrInput,
                        onValueChange = { utrInput = it.take(80) },
                        label = { Text("UPI UTR / Reference (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettlePayout(target, PayoutStatus.PAID, utrInput.ifBlank { null })
                        settlingPayout = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen)
                ) {
                    Text("Confirm Paid")
                }
            },
            dismissButton = {
                TextButton(onClick = { settlingPayout = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WalletMiniStat(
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
private fun BreakdownLine(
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
private fun PayoutStatusRow(payout: RiderPayoutDoc) {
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
                text = "${formatPaiseInr(payout.netAmountPaise)} → ${payout.upiId}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append("2% fee ${formatPaiseInr(payout.commissionPaise)}")
                    if (!payout.utrRef.isNullOrBlank()) append(" • UTR: ${payout.utrRef}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
