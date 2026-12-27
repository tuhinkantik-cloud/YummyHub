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
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LiveOrderMapCanvas
import com.example.ui.components.OrderProgressStepper
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.formatOrderTime
import com.example.ui.theme.CardamomGreen

@Composable
fun OrdersScreen(
    orders: List<FoodOrder>,
    selectedOrderId: String?,
    onSelectOrder: (String) -> Unit,
    onCancelOrder: (FoodOrder) -> Unit,
    onReorder: (FoodOrder) -> Unit,
    onBrowseRestaurants: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeOrders = orders.filter {
        it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.REJECTED
    }
    val trackedOrder = orders.firstOrNull { it.id == selectedOrderId }
        ?: activeOrders.firstOrNull()
        ?: orders.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Orders & Live Tracking",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Real-time order updates and rider GPS coordinates",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (orders.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "No orders yet",
                    subtitle = "Order biryani, thali, or momos from Khowai, Kalyanpur or Teliamura kitchens to track live here.",
                    action = {
                        Button(onClick = onBrowseRestaurants) {
                            Text("Explore Restaurants")
                        }
                    }
                )
            }
        } else {
            if (trackedOrder != null) {
                item {
                    LiveTrackingCard(
                        order = trackedOrder,
                        onCancel = { onCancelOrder(trackedOrder) },
                        onReorder = { onReorder(trackedOrder) }
                    )
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Order History (${orders.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            items(orders, key = { it.id }) { order ->
                val isSelected = order.id == trackedOrder?.id
                OrderHistoryCard(
                    order = order,
                    selected = isSelected,
                    onTrack = { onSelectOrder(order.id) },
                    onReorder = { onReorder(order) }
                )
            }
        }
    }
}

@Composable
private fun LiveTrackingCard(
    order: FoodOrder,
    onCancel: () -> Unit,
    onReorder: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Order #${order.id.takeLast(5).uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = order.restaurantName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OrderStatusPill(order.statusEnum)
            }

            Spacer(Modifier.height(12.dp))
            LiveOrderMapCanvas(order = order)
            Spacer(Modifier.height(14.dp))
            OrderProgressStepper(status = order.statusEnum)
            Spacer(Modifier.height(14.dp))

            if (!order.riderName.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.DeliveryDining,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rider: ${order.riderName}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (order.riderLat != null) {
                                    "GPS: %.4f, %.4f".format(order.riderLat, order.riderLng)
                                } else "Heading to pickup",
                                style = MaterialTheme.typography.bodySmall,
                                color = CardamomGreen
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Deliver to: ${order.deliveryAddress} (${order.zone})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${order.paymentMethodEnum.label} • ${order.paymentStatusEnum.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CardamomGreen
                    )
                    Text(
                        text = "Ref: ${order.paymentRef}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "₹${order.totalInr}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))
            if (order.statusEnum == OrderStatus.PLACED) {
                OutlinedButton(
                    onClick = onCancel,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_order_button")
                ) {
                    Text("Cancel Order")
                }
            } else if (order.statusEnum == OrderStatus.DELIVERED || order.statusEnum == OrderStatus.REJECTED) {
                Button(
                    onClick = onReorder,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reorder")
                }
            }
        }
    }
}

@Composable
private fun OrderHistoryCard(
    order: FoodOrder,
    selected: Boolean,
    onTrack: () -> Unit,
    onReorder: () -> Unit
) {
    Surface(
        onClick = onTrack,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_order_${order.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.restaurantName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${order.zone} • ${formatOrderTime(order.createdAt?.seconds)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OrderStatusPill(order.statusEnum)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!order.rejectionReason.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Note: ${order.rejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₹${order.totalInr} • ${order.paymentMethodEnum.label}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onTrack,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Track", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onReorder,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Reorder", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
