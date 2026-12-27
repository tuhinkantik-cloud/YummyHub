package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.data.RiderPayoutDoc
import com.example.data.ServiceZone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LiveOrderMapCanvas
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.RiderWalletCard
import com.example.ui.theme.CardamomContainer
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.SaffronAmber
import com.example.util.DeliveryNotificationHelper
import com.example.util.LiveLocationTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
fun RiderDeliveryScreen(
    selectedZone: ServiceZone,
    riderOnline: Boolean,
    availableOrders: List<FoodOrder>,
    assignedOrders: List<FoodOrder>,
    payouts: List<RiderPayoutDoc>,
    savedUpiId: String?,
    simulatingOrderId: String?,
    busyOrderId: String?,
    onToggleOnline: (Boolean) -> Unit,
    onClaimOrder: (FoodOrder, Double?, Double?) -> Unit,
    onStartAllottedDelivery: (FoodOrder, Double?, Double?) -> Unit,
    onSaveUpi: (String) -> Unit,
    onRequestWithdrawal: (String, Long, Int) -> Unit,
    onPushGpsPoint: (String, Double, Double, Double) -> Unit,
    onStartSimRoute: (FoodOrder) -> Unit,
    onStopSimRoute: () -> Unit,
    onMarkDelivered: (FoodOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tracker = remember(context) { LiveLocationTracker(context) }

    var hasLocationPerm by remember { mutableStateOf(tracker.hasLocationPermission()) }
    var hasNotifPerm by remember { mutableStateOf(DeliveryNotificationHelper.hasNotificationPermission(context)) }
    var liveGpsEnabled by remember { mutableStateOf(false) }
    var lastGpsStatus by remember { mutableStateOf<String?>(null) }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPerm = granted
        if (granted) liveGpsEnabled = true
        else lastGpsStatus = "Location permission denied. You can still use Demo Route simulation."
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val activeDeliveries = assignedOrders.filter { it.statusEnum == OrderStatus.OUT_FOR_DELIVERY }
    val allottedPending = assignedOrders.filter {
        it.statusEnum == OrderStatus.PLACED ||
            it.statusEnum == OrderStatus.ACCEPTED ||
            it.statusEnum == OrderStatus.PREPARING ||
            it.statusEnum == OrderStatus.READY_FOR_PICKUP
    }
    val completedDeliveries = assignedOrders.filter { it.statusEnum == OrderStatus.DELIVERED }
    val openPickupQueue = remember(availableOrders) {
        availableOrders.filter { it.riderId.isNullOrBlank() }
    }
    val earningsInr = completedDeliveries.sumOf { (it.deliveryFeeInr.toInt().coerceAtLeast(25)) + 15 }

    // Stream live device GPS coordinates into active Firestore order when enabled
    val primaryActiveOrderId = activeDeliveries.firstOrNull()?.id
    LaunchedEffect(liveGpsEnabled, hasLocationPerm, primaryActiveOrderId) {
        if (liveGpsEnabled && hasLocationPerm && primaryActiveOrderId != null) {
            lastGpsStatus = "Streaming live device GPS..."
            tracker.locationUpdatesFlow(intervalMillis = 4000L)
                .catch { e ->
                    if (e is CancellationException) throw e
                    lastGpsStatus = e.localizedMessage ?: "GPS stream paused"
                }
                .collect { point ->
                    onPushGpsPoint(primaryActiveOrderId, point.lat, point.lng, point.bearingDeg)
                    lastGpsStatus = "GPS sent: %.4f, %.4f".format(point.lat, point.lng)
                }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Rider Partner Desk",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Live pickup alerts & GPS delivery tracking in ${selectedZone.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Rider Online & Earnings Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (riderOnline) CardamomContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (riderOnline) CardamomGreen else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (riderOnline) CardamomGreen else Color.Gray),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.DeliveryDining,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (riderOnline) "You are Online" else "You are Offline",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${completedDeliveries.size} delivered • Est. earned ₹$earningsInr",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = riderOnline,
                        onCheckedChange = onToggleOnline,
                        modifier = Modifier.testTag("rider_online_switch")
                    )
                }
            }
        }

        // Rider Wallet Card (Delivered orders count, 2% auto commission, UPI transfer)
        item {
            RiderWalletCard(
                deliveredOrders = completedDeliveries,
                payouts = payouts,
                savedUpiId = savedUpiId,
                isBusy = busyOrderId == "rider_payout",
                onSaveUpi = onSaveUpi,
                onRequestWithdrawal = onRequestWithdrawal
            )
        }

        // Permission Chips Row (Notifications + Live GPS)
        if (!hasNotifPerm || !hasLocationPerm) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Enable Rider Alerts & GPS", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                OutlinedButton(
                                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Allow Alerts", maxLines = 1)
                                }
                            }
                            if (!hasLocationPerm) {
                                Button(
                                    onClick = {
                                        locationPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.GpsFixed, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Allow GPS", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Delivery Section
        if (activeDeliveries.isNotEmpty()) {
            item {
                Text(
                    text = "Active Delivery",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(activeDeliveries, key = { it.id }) { order ->
                val isSimulating = simulatingOrderId == order.id
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = order.restaurantName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OrderStatusPill(order.statusEnum)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Drop: ${order.deliveryAddress} (${order.zone})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Customer: ${order.customerName} • Collect: ${if (order.paymentMethod == "COD") "₹${order.totalInr} Cash" else "PREPAID"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (order.paymentMethod == "COD") SaffronAmber else CardamomGreen
                        )
                        Spacer(Modifier.height(10.dp))
                        LiveOrderMapCanvas(order = order)
                        if (lastGpsStatus != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = lastGpsStatus ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = CardamomGreen
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (!hasLocationPerm) {
                                        locationPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    } else {
                                        liveGpsEnabled = !liveGpsEnabled
                                        if (!liveGpsEnabled) lastGpsStatus = "Device GPS paused"
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.GpsFixed, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (liveGpsEnabled) "GPS Live" else "Share GPS", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isSimulating) onStopSimRoute() else onStartSimRoute(order)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sim_route_${order.id}")
                            ) {
                                Icon(
                                    if (isSimulating) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    null,
                                    Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSimulating) "Stop Demo" else "Demo Route", maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                liveGpsEnabled = false
                                onMarkDelivered(order)
                            },
                            enabled = busyOrderId != order.id,
                            colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("deliver_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark Delivered", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Pre-Allotted Orders (auto-assigned on order placement or by Admin)
        if (allottedPending.isNotEmpty()) {
            item {
                Text(
                    text = "Auto-Allotted / Assigned Orders (${allottedPending.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(allottedPending, key = { "allot_${it.id}" }) { order ->
                val isReady = order.statusEnum == OrderStatus.READY_FOR_PICKUP
                val estPayout = order.deliveryFeeInr.toInt().coerceAtLeast(25) + 15
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isReady) 1.5.dp else 1.dp,
                        color = if (isReady) CardamomGreen else SaffronAmber
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("allotted_order_${order.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(order.restaurantName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "#${order.id.takeLast(5).uppercase()} • Earn ₹$estPayout",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CardamomGreen
                                )
                            }
                            OrderStatusPill(order.statusEnum)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Drop: ${order.deliveryAddress} (${order.zone})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Customer: ${order.customerName} • ${order.itemCount} items • ${order.paymentMethodEnum.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        if (isReady) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val last = tracker.getLastLocationOrNull()
                                        onStartAllottedDelivery(order, last?.lat, last?.lng)
                                    }
                                },
                                enabled = busyOrderId != order.id,
                                colors = ButtonDefaults.buttonColors(containerColor = CardamomGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_allotted_${order.id}")
                            ) {
                                Text("Pick Up & Start GPS Delivery", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when (order.statusEnum) {
                                        OrderStatus.PLACED -> "New order allotted! Waiting for restaurant to accept..."
                                        OrderStatus.ACCEPTED -> "Kitchen accepted! Preparing soon..."
                                        else -> "Kitchen is cooking! Stay ready for pickup..."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Available Pickups Ready in Zone
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Open Pickups in ${selectedZone.label} (${openPickupQueue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (openPickupQueue.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.DeliveryDining,
                    title = "No pickup alerts right now",
                    subtitle = "Orders allotted to you by Admin or marked Ready in ${selectedZone.label} appear here instantly."
                )
            }
        } else {
            items(openPickupQueue, key = { it.id }) { order ->
                val estPayout = order.deliveryFeeInr.toInt().coerceAtLeast(25) + 15
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pickup_order_${order.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(order.restaurantName, style = MaterialTheme.typography.titleMedium)
                            Surface(color = CardamomContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "Earn ₹$estPayout",
                                    color = CardamomGreen,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Drop to: ${order.deliveryAddress}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${order.itemCount} items • ${order.paymentMethodEnum.label} • #${order.id.takeLast(5).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val last = tracker.getLastLocationOrNull()
                                    onClaimOrder(order, last?.lat, last?.lng)
                                }
                            },
                            enabled = riderOnline && busyOrderId != order.id,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("claim_delivery_${order.id}")
                        ) {
                            Text(if (riderOnline) "Accept Pickup & Start GPS" else "Go Online to Accept")
                        }
                    }
                }
            }
        }
    }
}
