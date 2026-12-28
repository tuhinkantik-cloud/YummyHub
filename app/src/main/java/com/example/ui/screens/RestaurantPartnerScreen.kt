package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CatalogData
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.data.PayoutMethod
import com.example.data.Restaurant
import com.example.data.RestaurantPayoutDoc
import com.example.data.RestaurantStatusDoc
import com.example.data.ServiceZone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.RestaurantWalletCard
import com.example.ui.components.formatOrderTime
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.SaffronAmber

@Composable
fun RestaurantPartnerScreen(
    selectedZone: ServiceZone,
    currentUserId: String,
    managedRestaurantId: String?,
    orders: List<FoodOrder>,
    payouts: List<RestaurantPayoutDoc>,
    savedUpiId: String?,
    savedAccountHolder: String?,
    savedBankAccount: String?,
    savedBankIfsc: String?,
    restaurantStatuses: Map<String, RestaurantStatusDoc>,
    busyOrderId: String?,
    onAdvanceOrder: (FoodOrder, OrderStatus, String?) -> Unit,
    onToggleRestaurantOpen: (Restaurant, Boolean) -> Unit,
    onLinkRestaurant: (Restaurant) -> Unit,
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
    var rejectingOrder by remember { mutableStateOf<FoodOrder?>(null) }
    var rejectionReason by remember { mutableStateOf("Item currently out of stock") }

    val pendingCount = orders.count { it.statusEnum == OrderStatus.PLACED }
    val kitchenCount = orders.count {
        it.statusEnum == OrderStatus.ACCEPTED || it.statusEnum == OrderStatus.PREPARING
    }
    val completedSales = orders.filter { it.statusEnum == OrderStatus.DELIVERED }.sumOf { it.totalInr }
    val zoneKitchens = remember(selectedZone) { CatalogData.restaurantsForZone(selectedZone) }
    val linkedRestaurant = remember(managedRestaurantId) {
        managedRestaurantId?.let { CatalogData.findById(it) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Restaurant Partner Hub",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Accept or reject incoming orders & dispatch riders in ${selectedZone.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PartnerStatCard("Pending", "$pendingCount", SaffronAmber, Modifier.weight(1f))
                PartnerStatCard("Cooking", "$kitchenCount", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                PartnerStatCard("Sales", "₹$completedSales", CardamomGreen, Modifier.weight(1f))
            }
        }

        // Restaurant Wallet (Live Sales, Net Received, UPI/Bank Withdrawal & 2% Admin Commission)
        item {
            RestaurantWalletCard(
                restaurantId = linkedRestaurant?.id ?: managedRestaurantId.orEmpty(),
                restaurantName = linkedRestaurant?.name ?: "Partner Kitchen",
                orders = orders,
                payouts = payouts,
                savedUpiId = savedUpiId,
                savedAccountHolder = savedAccountHolder,
                savedBankAccount = savedBankAccount,
                savedBankIfsc = savedBankIfsc,
                isBusy = busyOrderId == "restaurant_payout",
                onSaveUpi = onSaveUpi,
                onSaveBank = onSaveBank,
                onRequestWithdrawal = onRequestWithdrawal
            )
        }

        // My Linked Restaurant Card (auto-routes customer orders to this account)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (linkedRestaurant == null) 1.5.dp else 1.dp,
                    color = if (linkedRestaurant == null) SaffronAmber else CardamomGreen
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = null,
                            tint = if (linkedRestaurant == null) SaffronAmber else CardamomGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (linkedRestaurant != null) "Linked: ${linkedRestaurant.name}"
                            else "Link Your Restaurant Kitchen",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (linkedRestaurant != null)
                            "Customer orders placed for ${linkedRestaurant.name} (${linkedRestaurant.zone.label}) route directly to this panel."
                        else
                            "Choose your kitchen in ${selectedZone.label} below so incoming customer orders are allotted to your account automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    zoneKitchens.forEach { rest ->
                        val doc = restaurantStatuses[rest.id]
                        val isMine = (doc?.ownerId == currentUserId) || (managedRestaurantId == rest.id)
                        val isOpen = doc?.acceptingOrders ?: true
                        val linkingThis = busyOrderId == "link_${rest.id}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rest.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = when {
                                        isMine && isOpen -> "Your Kitchen • Accepting orders"
                                        isMine && !isOpen -> "Your Kitchen • Paused"
                                        else -> "Tap Link to claim kitchen"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isMine && isOpen -> CardamomGreen
                                        isMine -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (isMine) {
                                Switch(
                                    checked = isOpen,
                                    onCheckedChange = { onToggleRestaurantOpen(rest, it) },
                                    modifier = Modifier.testTag("toggle_rest_${rest.id}")
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { onLinkRestaurant(rest) },
                                    enabled = !linkingThis,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("link_rest_${rest.id}")
                                ) {
                                    Text(if (linkingThis) "Linking..." else "Link")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Incoming & Active Orders (${orders.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (orders.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Restaurant,
                    title = "Waiting for allotted orders",
                    subtitle = if (linkedRestaurant == null)
                        "Link your restaurant above (or ask Admin to assign your account) to receive incoming customer orders."
                    else
                        "New orders placed for ${linkedRestaurant.name} or allotted by Admin will appear here in real time."
                )
            }
        } else {
            items(orders, key = { it.id }) { order ->
                PartnerOrderCard(
                    order = order,
                    busy = busyOrderId == order.id,
                    onAccept = { onAdvanceOrder(order, OrderStatus.ACCEPTED, null) },
                    onReject = {
                        rejectionReason = "Item currently out of stock"
                        rejectingOrder = order
                    },
                    onStartPreparing = { onAdvanceOrder(order, OrderStatus.PREPARING, null) },
                    onMarkReady = { onAdvanceOrder(order, OrderStatus.READY_FOR_PICKUP, null) }
                )
            }
        }
    }

    // Rejection reason dialog
    val dialogOrder = rejectingOrder
    if (dialogOrder != null) {
        AlertDialog(
            onDismissRequest = { rejectingOrder = null },
            title = { Text("Reject Order #${dialogOrder.id.takeLast(5).uppercase()}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Prepaid UPI/Card payments will automatically be marked Refunded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rejectionReason,
                        onValueChange = { rejectionReason = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAdvanceOrder(dialogOrder, OrderStatus.REJECTED, rejectionReason)
                        rejectingOrder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reject Order")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingOrder = null }) {
                    Text("Keep Order")
                }
            }
        )
    }
}

@Composable
private fun PartnerStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PartnerOrderCard(
    order: FoodOrder,
    busy: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onStartPreparing: () -> Unit,
    onMarkReady: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (order.statusEnum == OrderStatus.PLACED) 1.5.dp else 1.dp,
            color = if (order.statusEnum == OrderStatus.PLACED) SaffronAmber
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("partner_order_${order.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${order.id.takeLast(5).uppercase()} • ${order.restaurantName}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${order.zone} • ${formatOrderTime(order.createdAt?.seconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OrderStatusPill(order.statusEnum)
            }
            Spacer(Modifier.height(8.dp))
            Text(order.itemsSummary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Customer: ${order.customerName} • ₹${order.totalInr} (${order.paymentMethodEnum.label})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Address: ${order.deliveryAddress}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!order.riderName.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.DeliveryDining,
                        contentDescription = null,
                        tint = CardamomGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Allotted Rider: ${order.riderName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CardamomGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            when (order.statusEnum) {
                OrderStatus.PLACED -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onReject,
                            enabled = !busy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("reject_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reject")
                        }
                        Button(
                            onClick = onAccept,
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("accept_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Accept")
                        }
                    }
                }
                OrderStatus.ACCEPTED -> {
                    Button(
                        onClick = onStartPreparing,
                        enabled = !busy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_prep_${order.id}")
                    ) {
                        Text("Start Preparing Order")
                    }
                }
                OrderStatus.PREPARING -> {
                    Button(
                        onClick = onMarkReady,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mark_ready_${order.id}")
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ready for Pickup (Alert Riders)")
                    }
                }
                else -> Unit
            }
        }
    }
}
