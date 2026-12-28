package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CatalogData
import com.example.data.FoodOrder
import com.example.data.KhowaiBitesRepository
import com.example.data.OrderStatus
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.PayoutStatus
import com.example.data.Restaurant
import com.example.data.RestaurantPayoutDoc
import com.example.data.RestaurantStatusDoc
import com.example.data.RiderPayoutDoc
import com.example.data.ServiceZone
import com.example.data.UserProfile
import com.example.ui.components.AdminCommissionWalletCard
import com.example.ui.components.DistrictOverviewMapCanvas
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.formatOrderTime
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.SaffronAmber

@Composable
fun AdminOwnerScreen(
    isOwnerAdmin: Boolean,
    currentEmail: String?,
    allOrders: List<FoodOrder>,
    allUsers: List<UserProfile>,
    allPayouts: List<RiderPayoutDoc>,
    allRestaurantPayouts: List<RestaurantPayoutDoc>,
    restaurantStatuses: Map<String, RestaurantStatusDoc>,
    busyOrderId: String?,
    onAdminOverrideOrder: (FoodOrder, OrderStatus, String?) -> Unit,
    onAdminAllotOrder: (FoodOrder, String?, String?, String?) -> Unit,
    onAdminAssignRestaurantOwner: (Restaurant, String, String) -> Unit,
    onSettlePayout: (RiderPayoutDoc, PayoutStatus, String?) -> Unit,
    onSettleRestaurantPayout: (RestaurantPayoutDoc, PayoutStatus, String?) -> Unit,
    onToggleRestaurantOpen: (Restaurant, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isOwnerAdmin) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.Lock,
                title = "Owner Admin Access Only",
                subtitle = "Signed in as ${currentEmail ?: "guest"}. The live control tower is restricted to the verified owner account (${KhowaiBitesRepository.OWNER_ADMIN_EMAIL})."
            )
        }
        return
    }

    var zoneFilter by remember { mutableStateOf<ServiceZone?>(null) }
    var searchText by remember { mutableStateOf("") }
    var inspectingOrder by remember { mutableStateOf<FoodOrder?>(null) }
    var assigningKitchen by remember { mutableStateOf<Restaurant?>(null) }

    val usersById = remember(allUsers) { allUsers.associateBy { it.userId } }
    val partnerCandidates = remember(allUsers) {
        allUsers.sortedWith(
            compareByDescending<UserProfile> { it.activeRole == "RESTAURANT" }
                .thenBy { it.displayName.lowercase() }
        )
    }
    val riderCandidates = remember(allUsers) {
        allUsers.sortedWith(
            compareByDescending<UserProfile> { it.activeRole == "RIDER" }
                .thenBy { it.displayName.lowercase() }
        )
    }

    val totalRevenue = allOrders
        .filter { it.statusEnum != OrderStatus.REJECTED }
        .sumOf { it.totalInr }
    val activeOrdersCount = allOrders.count {
        it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.REJECTED
    }
    val deliveredCount = allOrders.count { it.statusEnum == OrderStatus.DELIVERED }
    val refundedTotal = allOrders
        .filter { it.paymentStatusEnum == PaymentStatus.REFUNDED }
        .sumOf { it.totalInr }

    val upiTotal = allOrders.filter { it.paymentMethodEnum == PaymentMethod.UPI && it.statusEnum != OrderStatus.REJECTED }.sumOf { it.totalInr }
    val cardTotal = allOrders.filter { it.paymentMethodEnum == PaymentMethod.CARD && it.statusEnum != OrderStatus.REJECTED }.sumOf { it.totalInr }
    val codTotal = allOrders.filter { it.paymentMethodEnum == PaymentMethod.COD && it.statusEnum != OrderStatus.REJECTED }.sumOf { it.totalInr }

    val filteredOrders = remember(allOrders, zoneFilter, searchText) {
        allOrders.filter { order ->
            val matchesZone = zoneFilter == null || order.zoneEnum == zoneFilter
            val q = searchText.trim()
            val matchesSearch = q.isBlank() ||
                order.id.contains(q, ignoreCase = true) ||
                order.restaurantName.contains(q, ignoreCase = true) ||
                order.customerName.contains(q, ignoreCase = true) ||
                (order.riderName?.contains(q, ignoreCase = true) == true) ||
                order.itemsSummary.contains(q, ignoreCase = true)
            matchesZone && matchesSearch
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Owner Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Owner Control Tower",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Live monitoring • Khowai, Kalyanpur & Teliamura",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2x2 KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile("Gross Revenue", "₹$totalRevenue", CardamomGreen, Modifier.weight(1f))
                    AdminKpiTile("Live Orders", "$activeOrdersCount", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile("Delivered", "$deliveredCount", InfoBlue, Modifier.weight(1f))
                    AdminKpiTile("Users / Refunded", "${allUsers.size} • ₹$refundedTotal", SaffronAmber, Modifier.weight(1f))
                }
            }
        }

        // Admin Overall 2% Commission Wallet (Restaurant + Rider) & Payout Approvals
        item {
            AdminCommissionWalletCard(
                allOrders = allOrders,
                allPayouts = allPayouts,
                allRestaurantPayouts = allRestaurantPayouts,
                busyOrderId = busyOrderId,
                onSettlePayout = onSettlePayout,
                onSettleRestaurantPayout = onSettleRestaurantPayout
            )
        }

        // Live District Overview Map
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Live District Activity Map",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                DistrictOverviewMapCanvas(orders = allOrders)
            }
        }

        // Zone-wise Breakdown
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Zone Performance", style = MaterialTheme.typography.titleMedium)
                    val maxOrders = ServiceZone.entries.maxOf { z ->
                        allOrders.count { it.zoneEnum == z }
                    }.coerceAtLeast(1)

                    ServiceZone.entries.forEach { zone ->
                        val zoneOrders = allOrders.filter { it.zoneEnum == zone }
                        val zoneRev = zoneOrders.filter { it.statusEnum != OrderStatus.REJECTED }.sumOf { it.totalInr }
                        val progress = zoneOrders.size.toFloat() / maxOrders.toFloat()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${zone.label} (${zoneOrders.size} orders)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "₹$zoneRev",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CardamomGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }
                }
            }
        }

        // Payment Method Split
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Payment Breakdown", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PaymentSplitPill("UPI", "₹$upiTotal", CardamomGreen, Modifier.weight(1f))
                        PaymentSplitPill("Card", "₹$cardTotal", InfoBlue, Modifier.weight(1f))
                        PaymentSplitPill("COD", "₹$codTotal", SaffronAmber, Modifier.weight(1f))
                    }
                }
            }
        }

        // Master Restaurant Status Switches across all 3 towns
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Storefront, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("All Kitchens Master Switch", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    CatalogData.restaurants.forEachIndexed { idx, rest ->
                        val doc = restaurantStatuses[rest.id]
                        val isOpen = doc?.acceptingOrders ?: true
                        val ownerName = doc?.ownerId?.let { usersById[it]?.displayName }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rest.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${rest.zone.label} • ${if (isOpen) "Live" else "Paused"} • Partner: ${ownerName ?: "Unlinked"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ownerName == null) SaffronAmber
                                    else if (isOpen) CardamomGreen
                                    else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { assigningKitchen = rest },
                                modifier = Modifier.testTag("admin_assign_kitchen_${rest.id}")
                            ) {
                                Text("Assign")
                            }
                            Switch(
                                checked = isOpen,
                                onCheckedChange = { onToggleRestaurantOpen(rest, it) },
                                modifier = Modifier.testTag("admin_toggle_${rest.id}")
                            )
                        }
                        if (idx < CatalogData.restaurants.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        // Live All-Orders Feed with Search & Town Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Live Order Feed (${filteredOrders.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text("Search order ID, customer, kitchen, rider...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_order_search")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = zoneFilter == null,
                            onClick = { zoneFilter = null },
                            label = { Text("All Towns") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                    items(ServiceZone.entries) { zone ->
                        FilterChip(
                            selected = zoneFilter == zone,
                            onClick = { zoneFilter = zone },
                            label = { Text(zone.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        if (filteredOrders.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "No matching orders",
                    subtitle = "Orders placed across Khowai, Kalyanpur & Teliamura appear here instantly."
                )
            }
        } else {
            items(filteredOrders, key = { it.id }) { order ->
                val kitchenOwnerName = usersById[order.restaurantOwnerId]?.displayName
                    ?: if (order.restaurantOwnerId.startsWith("unassigned_")) "Unassigned" else "Linked"
                AdminOrderRow(
                    order = order,
                    kitchenOwnerLabel = kitchenOwnerName,
                    onManage = { inspectingOrder = order }
                )
            }
        }

        // Registered Users Directory
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.People, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Registered Accounts (${allUsers.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    allUsers.take(15).forEachIndexed { idx, user ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${user.email ?: user.phone ?: "no contact"} • ${user.selectedZone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = user.activeRole,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (idx < (allUsers.take(15).lastIndex)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    // Admin Override & Allotment Dialog
    val order = inspectingOrder
    if (order != null) {
        val busy = busyOrderId == order.id
        var pickedPartnerUid by remember(order.id) { mutableStateOf(order.restaurantOwnerId.takeUnless { it.startsWith("unassigned_") }) }
        var pickedRider by remember(order.id) {
            mutableStateOf(order.riderId?.let { usersById[it] })
        }

        AlertDialog(
            onDismissRequest = { inspectingOrder = null },
            title = { Text("Manage & Allot #${order.id.takeLast(5).uppercase()}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${order.restaurantName} (${order.zone})", fontWeight = FontWeight.Bold)
                    Text("Customer: ${order.customerName} • ${order.customerPhone}", style = MaterialTheme.typography.bodySmall)
                    Text("Items: ${order.itemsSummary}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Payment: ${order.paymentMethodEnum.label} • ${order.paymentStatusEnum.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CardamomGreen
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Storefront, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Allot Restaurant Partner:", style = MaterialTheme.typography.titleSmall)
                    }
                    if (partnerCandidates.isEmpty()) {
                        Text("No registered accounts yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(partnerCandidates, key = { "p_${it.userId}" }) { candidate ->
                                FilterChip(
                                    selected = pickedPartnerUid == candidate.userId,
                                    onClick = { pickedPartnerUid = candidate.userId },
                                    label = {
                                        Text(
                                            text = if (candidate.activeRole == "RESTAURANT") "${candidate.displayName} ★" else candidate.displayName,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DeliveryDining, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Allot Delivery Rider:", style = MaterialTheme.typography.titleSmall)
                    }
                    if (riderCandidates.isEmpty()) {
                        Text("No registered rider accounts yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(riderCandidates, key = { "r_${it.userId}" }) { candidate ->
                                FilterChip(
                                    selected = pickedRider?.userId == candidate.userId,
                                    onClick = { pickedRider = candidate },
                                    label = {
                                        Text(
                                            text = if (candidate.activeRole == "RIDER") "${candidate.displayName} ★" else candidate.displayName,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onAdminAllotOrder(
                                order,
                                pickedPartnerUid,
                                pickedRider?.userId,
                                pickedRider?.displayName
                            )
                            inspectingOrder = null
                        },
                        enabled = !busy && (pickedPartnerUid != null || pickedRider != null),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_save_allotment_button")
                    ) {
                        Text("Save Allotment")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Owner Override Actions:", style = MaterialTheme.typography.titleSmall)
                    Button(
                        onClick = {
                            onAdminOverrideOrder(order, OrderStatus.READY_FOR_PICKUP, null)
                            inspectingOrder = null
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark Ready (Alert Riders)")
                    }
                    Button(
                        onClick = {
                            onAdminOverrideOrder(order, OrderStatus.DELIVERED, null)
                            inspectingOrder = null
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Force Mark Delivered")
                    }
                    OutlinedButton(
                        onClick = {
                            onAdminOverrideOrder(order, OrderStatus.REJECTED, "Cancelled & refunded by Owner Admin")
                            inspectingOrder = null
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel & Refund Order")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { inspectingOrder = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Assign Kitchen Owner Dialog
    val kitchen = assigningKitchen
    if (kitchen != null) {
        AlertDialog(
            onDismissRequest = { assigningKitchen = null },
            title = { Text("Assign Partner for ${kitchen.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Every customer order placed for ${kitchen.name} (${kitchen.zone.label}) will auto-route to the selected partner account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (partnerCandidates.isEmpty()) {
                        Text("Ask the restaurant owner to sign in once via the Restaurant portal first.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        partnerCandidates.forEach { user ->
                            OutlinedButton(
                                onClick = {
                                    onAdminAssignRestaurantOwner(kitchen, user.userId, user.displayName)
                                    assigningKitchen = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "${user.displayName} (${user.activeRole})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { assigningKitchen = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun AdminKpiTile(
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
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PaymentSplitPill(
    label: String,
    amount: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AdminOrderRow(
    order: FoodOrder,
    kitchenOwnerLabel: String,
    onManage: () -> Unit
) {
    Surface(
        onClick = onManage,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_order_${order.id}")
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
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${order.zone} • ${formatOrderTime(order.createdAt?.seconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OrderStatusPill(order.statusEnum)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Customer: ${order.customerName} • Partner: $kitchenOwnerLabel • Rider: ${order.riderName ?: "Unassigned"}",
                style = MaterialTheme.typography.bodySmall,
                color = if (kitchenOwnerLabel == "Unassigned" || order.riderName.isNullOrBlank()) SaffronAmber
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${order.paymentMethodEnum.label} • ${order.paymentStatusEnum.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CardamomGreen
                )
                Text(
                    text = "₹${order.totalInr} • Manage →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
