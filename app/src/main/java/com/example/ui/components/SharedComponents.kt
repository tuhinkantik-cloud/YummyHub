package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.FoodOrder
import com.example.data.OrderStatus
import com.example.data.ServiceZone
import com.example.ui.theme.CardamomContainer
import com.example.ui.theme.CardamomGreen
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoBlueContainer
import com.example.ui.theme.MapGround
import com.example.ui.theme.MapParkGreen
import com.example.ui.theme.MapRoadColor
import com.example.ui.theme.MapWaterBlue
import com.example.ui.theme.NonVegRed
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.VegGreen
import com.example.util.GeoUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FoodAsyncImage(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        modifier = modifier
    )
}

@Composable
fun VegIndicatorDot(vegetarian: Boolean, modifier: Modifier = Modifier) {
    val color = if (vegetarian) VegGreen else NonVegRed
    Box(
        modifier = modifier
            .size(16.dp)
            .border(1.5.dp, color, RoundedCornerShape(4.dp))
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
fun OrderStatusPill(status: OrderStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        OrderStatus.PLACED -> SaffronContainer to Color(0xFF7A4800)
        OrderStatus.ACCEPTED, OrderStatus.PREPARING -> InfoBlueContainer to InfoBlue
        OrderStatus.READY_FOR_PICKUP -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        OrderStatus.OUT_FOR_DELIVERY -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
        OrderStatus.DELIVERED -> CardamomContainer to CardamomGreen
        OrderStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ZoneSelectorPill(
    zone: ServiceZone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier.testTag("zone_selector_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = "Selected town",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = zone.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZonePickerBottomSheet(
    currentZone: ServiceZone,
    onSelect: (ServiceZone) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Choose Delivery Town",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Live GPS delivery available across Khowai District, Tripura.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            ServiceZone.entries.forEach { zone ->
                val selected = zone == currentZone
                Surface(
                    onClick = {
                        onSelect(zone)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .testTag("zone_option_${zone.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surface
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = zone.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = zone.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
fun OrderProgressStepper(status: OrderStatus, modifier: Modifier = Modifier) {
    val steps = listOf(
        "Placed" to OrderStatus.PLACED,
        "Accepted" to OrderStatus.ACCEPTED,
        "Cooking" to OrderStatus.PREPARING,
        "Ready" to OrderStatus.READY_FOR_PICKUP,
        "On Way" to OrderStatus.OUT_FOR_DELIVERY,
        "Done" to OrderStatus.DELIVERED
    )
    if (status == OrderStatus.REJECTED) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                text = "This order was rejected or cancelled. Prepaid amounts are marked Refunded.",
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp)
            )
        }
        return
    }
    val currentStep = status.stepIndex
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, (label, _) ->
            val reached = index <= currentStep
            val isCurrent = index == currentStep
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isCurrent) 20.dp else 14.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                reached -> CardamomGreen
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                        .border(
                            width = if (isCurrent) 3.dp else 0.dp,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reached) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Stylized interactive map of a Khowai / Kalyanpur / Teliamura delivery route
 * rendering real GPS coordinates for Restaurant, Customer, and live Rider pin.
 */
@Composable
fun LiveOrderMapCanvas(
    order: FoodOrder,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "rider_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 2.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    val riderLat = order.riderLat ?: order.restaurantLat
    val riderLng = order.riderLng ?: order.restaurantLng
    val distKm = GeoUtils.distanceKm(riderLat, riderLng, order.customerLat, order.customerLng)
    val etaMins = if (order.statusEnum == OrderStatus.DELIVERED) 0 else GeoUtils.estimateEtaMinutes(distKm)

    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Base ground
                drawRect(color = MapGround)

                // Green park patches
                drawRoundRect(
                    color = MapParkGreen,
                    topLeft = Offset(w * 0.06f, h * 0.12f),
                    size = Size(w * 0.22f, h * 0.28f),
                    cornerRadius = CornerRadius(24f, 24f)
                )
                drawRoundRect(
                    color = MapParkGreen,
                    topLeft = Offset(w * 0.72f, h * 0.58f),
                    size = Size(w * 0.22f, h * 0.28f),
                    cornerRadius = CornerRadius(28f, 28f)
                )

                // Khowai River gentle curve
                val riverPath = Path().apply {
                    moveTo(0f, h * 0.80f)
                    cubicTo(w * 0.30f, h * 0.65f, w * 0.55f, h * 0.96f, w, h * 0.72f)
                }
                drawPath(
                    path = riverPath,
                    color = MapWaterBlue,
                    style = Stroke(width = 22f, cap = StrokeCap.Round)
                )

                // Town roads grid
                drawLine(MapRoadColor, Offset(0f, h * 0.38f), Offset(w, h * 0.30f), strokeWidth = 14f)
                drawLine(MapRoadColor, Offset(0f, h * 0.62f), Offset(w, h * 0.56f), strokeWidth = 10f)
                drawLine(MapRoadColor, Offset(w * 0.30f, 0f), Offset(w * 0.36f, h), strokeWidth = 12f)
                drawLine(MapRoadColor, Offset(w * 0.66f, 0f), Offset(w * 0.62f, h), strokeWidth = 10f)

                // Coordinate projection
                val restX = w * 0.24f
                val restY = h * 0.32f
                val custX = w * 0.76f
                val custY = h * 0.66f

                val dLat = order.customerLat - order.restaurantLat
                val dLng = order.customerLng - order.restaurantLng
                val denom = (dLat * dLat + dLng * dLng).coerceAtLeast(1e-9)
                val progress = (((riderLat - order.restaurantLat) * dLat + (riderLng - order.restaurantLng) * dLng) / denom)
                    .toFloat()
                    .coerceIn(0f, 1f)

                val riderX = restX + (custX - restX) * progress
                val riderY = restY + (custY - restY) * progress

                // Dashed route line
                drawLine(
                    color = primaryColor.copy(alpha = 0.55f),
                    start = Offset(restX, restY),
                    end = Offset(custX, custY),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
                // Completed leg
                drawLine(
                    color = CardamomGreen,
                    start = Offset(restX, restY),
                    end = Offset(riderX, riderY),
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )

                // Restaurant Pin (Saffron)
                drawCircle(Color.White, radius = 16f, center = Offset(restX, restY))
                drawCircle(SaffronAmber, radius = 11f, center = Offset(restX, restY))

                // Customer Pin (Cardamom Green)
                drawCircle(Color.White, radius = 16f, center = Offset(custX, custY))
                drawCircle(CardamomGreen, radius = 11f, center = Offset(custX, custY))

                // Pulsing Rider Live GPS Pin
                drawCircle(
                    color = primaryColor.copy(alpha = pulseAlpha),
                    radius = 16f * pulseScale,
                    center = Offset(riderX, riderY)
                )
                drawCircle(Color.White, radius = 18f, center = Offset(riderX, riderY))
                drawCircle(primaryColor, radius = 13f, center = Offset(riderX, riderY))
            }

            // Zone / Live GPS pill top-left
            Surface(
                color = Color.White.copy(alpha = 0.94f),
                shape = RoundedCornerShape(50),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = if (order.riderLat != null) CardamomGreen else primaryColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${order.zone} • ${if (order.riderLat != null) "Live GPS" else "Route Ready"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1F1612),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // ETA badge top-right
            Surface(
                color = Color(0xFF1F1612).copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (order.statusEnum == OrderStatus.DELIVERED) "Arrived" else "$etaMins mins",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = GeoUtils.formatDistance(distKm),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFBE4D)
                    )
                }
            }

            // Legend bar bottom
            Surface(
                color = Color.White.copy(alpha = 0.92f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MapLegendDot(SaffronAmber, Icons.Rounded.Storefront, "Kitchen")
                    MapLegendDot(primaryColor, Icons.Rounded.DeliveryDining, "Rider")
                    MapLegendDot(CardamomGreen, Icons.Rounded.LocationOn, "Drop")
                }
            }
        }
    }
}

@Composable
private fun MapLegendDot(color: Color, icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF1F1612)
        )
    }
}

/**
 * District-wide Live Overview Map for Owner Admin panel showing all active orders & zones.
 */
@Composable
fun DistrictOverviewMapCanvas(
    orders: List<FoodOrder>,
    modifier: Modifier = Modifier
) {
    val active = orders.filter { it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.REJECTED }
    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(color = MapGround)

                // Green hills along eastern border
                drawRoundRect(
                    color = MapParkGreen.copy(alpha = 0.7f),
                    topLeft = Offset(w * 0.70f, 0f),
                    size = Size(w * 0.30f, h),
                    cornerRadius = CornerRadius(40f, 40f)
                )

                // North-South corridor highway connecting Khowai -> Kalyanpur -> Teliamura
                val corridor = Path().apply {
                    moveTo(w * 0.42f, h * 0.14f)
                    cubicTo(w * 0.48f, h * 0.40f, w * 0.46f, h * 0.60f, w * 0.56f, h * 0.86f)
                }
                drawPath(corridor, MapRoadColor, style = Stroke(width = 18f, cap = StrokeCap.Round))
                drawPath(
                    corridor,
                    primaryColor.copy(alpha = 0.35f),
                    style = Stroke(
                        width = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                )

                // Town hubs
                val hubs = mapOf(
                    ServiceZone.KHOWAI to Offset(w * 0.42f, h * 0.20f),
                    ServiceZone.KALYANPUR to Offset(w * 0.47f, h * 0.52f),
                    ServiceZone.TELIAMURA to Offset(w * 0.56f, h * 0.82f)
                )

                hubs.forEach { (zone, center) ->
                    val count = active.count { it.zoneEnum == zone }
                    drawCircle(
                        color = if (count > 0) primaryColor.copy(alpha = 0.18f) else CardamomGreen.copy(alpha = 0.14f),
                        radius = 34f + (count * 6f).coerceAtMost(24f),
                        center = center
                    )
                    drawCircle(Color.White, radius = 14f, center = center)
                    drawCircle(
                        color = if (count > 0) primaryColor else CardamomGreen,
                        radius = 9f,
                        center = center
                    )
                }
            }

            // Town callout chips
            DistrictTownBadge(
                zone = ServiceZone.KHOWAI,
                activeCount = active.count { it.zoneEnum == ServiceZone.KHOWAI },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 26.dp)
            )
            DistrictTownBadge(
                zone = ServiceZone.KALYANPUR,
                activeCount = active.count { it.zoneEnum == ServiceZone.KALYANPUR },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp)
            )
            DistrictTownBadge(
                zone = ServiceZone.TELIAMURA,
                activeCount = active.count { it.zoneEnum == ServiceZone.TELIAMURA },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 22.dp)
            )

            Surface(
                color = Color(0xFF1F1612).copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = "${active.size} Live Orders",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun DistrictTownBadge(
    zone: ServiceZone,
    activeCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = zone.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1612)
            )
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (activeCount > 0) Color(0xFFFFE5D8) else CardamomContainer)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "$activeCount live",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activeCount > 0) Color(0xFFD3400C) else CardamomGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

fun formatOrderTime(epochSeconds: Long?): String {
    if (epochSeconds == null || epochSeconds <= 0L) return "Just now"
    val fmt = SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault())
    return fmt.format(Date(epochSeconds * 1000L))
}
