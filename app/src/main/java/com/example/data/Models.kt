package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ServiceZone(
    val label: String,
    val subtitle: String,
    val centerLat: Double,
    val centerLng: Double,
    val defaultLandmark: String
) {
    KHOWAI(
        label = "Khowai",
        subtitle = "Subhas Park • Office Tilla • Hospital Chowmuhani",
        centerLat = 24.0666,
        centerLng = 91.6064,
        defaultLandmark = "Office Tilla, Near Subhas Park, Khowai"
    ),
    KALYANPUR(
        label = "Kalyanpur",
        subtitle = "Kalyanpur Bazar • Kamalnagar Road • NH-208A",
        centerLat = 23.9522,
        centerLng = 91.6164,
        defaultLandmark = "Kalyanpur Bazar Main Road, Near High School"
    ),
    TELIAMURA(
        label = "Teliamura",
        subtitle = "Teliamura Market • Karailong • NH-08 Station Rd",
        centerLat = 23.8442,
        centerLng = 91.6356,
        defaultLandmark = "Karailong, Station Road, Teliamura"
    );

    companion object {
        fun fromLabel(raw: String?): ServiceZone =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: KHOWAI
    }
}

enum class AppRole(val label: String) {
    CUSTOMER("Order"),
    RESTAURANT("Partner"),
    RIDER("Rider"),
    ADMIN("Admin");

    companion object {
        fun fromRaw(raw: String?): AppRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class OrderStatus(val label: String, val stepIndex: Int) {
    PLACED("Order Placed", 0),
    ACCEPTED("Accepted", 1),
    PREPARING("Preparing", 2),
    READY_FOR_PICKUP("Ready for Pickup", 3),
    OUT_FOR_DELIVERY("Out for Delivery", 4),
    DELIVERED("Delivered", 5),
    REJECTED("Rejected / Cancelled", -1);

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PLACED
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CARD("Card"),
    COD("Cash on Delivery");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    COD_PENDING("Pay on Delivery"),
    REFUNDED("Refunded");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: COD_PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val selectedZone: String = ServiceZone.KHOWAI.label,
    val deliveryAddress: String? = null,
    val activeRole: String = AppRole.CUSTOMER.name,
    val riderOnline: Boolean = false,
    val managedRestaurantId: String? = null,
    val riderUpiId: String? = null,
    val restaurantUpiId: String? = null,
    val restaurantBankAccount: String? = null,
    val restaurantBankIfsc: String? = null,
    val restaurantAccountHolder: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FoodOrder(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val customerLat: Double = ServiceZone.KHOWAI.centerLat,
    val customerLng: Double = ServiceZone.KHOWAI.centerLng,
    val zone: String = ServiceZone.KHOWAI.label,
    val restaurantId: String = "",
    val restaurantName: String = "",
    val restaurantOwnerId: String = "",
    val restaurantLat: Double = ServiceZone.KHOWAI.centerLat,
    val restaurantLng: Double = ServiceZone.KHOWAI.centerLng,
    val itemsSummary: String = "",
    val itemCount: Long = 0L,
    val subtotalInr: Long = 0L,
    val deliveryFeeInr: Long = 0L,
    val discountInr: Long = 0L,
    val totalInr: Long = 0L,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val paymentStatus: String = PaymentStatus.PAID.name,
    val paymentRef: String = "",
    val status: String = OrderStatus.PLACED.name,
    val rejectionReason: String? = null,
    val riderId: String? = null,
    val riderName: String? = null,
    val riderLat: Double? = null,
    val riderLng: Double? = null,
    val riderHeading: Double? = null,
    val riderUpdatedAt: Timestamp? = null,
    val estimatedMinutes: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: OrderStatus get() = OrderStatus.fromRaw(status)
    val zoneEnum: ServiceZone get() = ServiceZone.fromLabel(zone)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
    val paymentStatusEnum: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
}

@Keep
@IgnoreExtraProperties
data class RestaurantStatusDoc(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val restaurantId: String = "",
    val zone: String = ServiceZone.KHOWAI.label,
    val acceptingOrders: Boolean = true,
    val prepTimeMinutes: Long = 25L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MenuItem(
    val id: String,
    val name: String,
    val description: String,
    val priceInr: Int,
    val vegetarian: Boolean,
    val bestseller: Boolean = false,
    val category: String,
    @DrawableRes val imageRes: Int
)

data class Restaurant(
    val id: String,
    val name: String,
    val zone: ServiceZone,
    val cuisine: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val rating: Double,
    val ratingCount: String,
    val deliveryMins: Int,
    val deliveryFeeInr: Int,
    val pureVeg: Boolean,
    val offerText: String?,
    val upiId: String,
    @DrawableRes val heroImageRes: Int,
    val menu: List<MenuItem>
)

data class CartEntry(
    val item: MenuItem,
    val quantity: Int
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PayoutStatus(val label: String) {
    PENDING("Pending Settlement"),
    PAID("Paid to Bank UPI"),
    REJECTED("Rejected / Refunded");

    companion object {
        fun fromRaw(raw: String?): PayoutStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class RiderPayoutDoc(
    @DocumentId val id: String = "",
    val riderId: String = "",
    val riderName: String = "",
    val upiId: String = "",
    val grossAmountPaise: Long = 0L,
    val commissionPaise: Long = 0L,
    val netAmountPaise: Long = 0L,
    val deliveredOrdersCount: Long = 0L,
    val status: String = PayoutStatus.PENDING.name,
    val utrRef: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: PayoutStatus get() = PayoutStatus.fromRaw(status)
}

fun riderGrossOrderPayoutPaise(deliveryFeeInr: Long): Long =
    (deliveryFeeInr.coerceAtLeast(25L) + 15L) * 100L

fun calculateAdminCommissionPaise(grossPaise: Long): Long =
    (grossPaise.coerceAtLeast(0L) * 2L) / 100L

fun formatPaiseInr(paise: Long): String {
    val safe = paise.coerceAtLeast(0L)
    val rupees = safe / 100L
    val rem = safe % 100L
    return if (rem == 0L) "₹$rupees" else "₹$rupees.${rem.toString().padStart(2, '0')}"
}

fun isValidUpiId(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.length in 5..80 && Regex("^[a-zA-Z0-9._\\-]{2,64}@[a-zA-Z0-9]{2,32}$").matches(trimmed)
}

enum class PayoutMethod(val label: String) {
    UPI("UPI ID"),
    BANK("Bank Account");

    companion object {
        fun fromRaw(raw: String?): PayoutMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

@Keep
@IgnoreExtraProperties
data class RestaurantPayoutDoc(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val payoutMethod: String = PayoutMethod.UPI.name,
    val destination: String = "",
    val upiId: String? = null,
    val bankAccount: String? = null,
    val bankIfsc: String? = null,
    val accountHolder: String? = null,
    val grossAmountPaise: Long = 0L,
    val commissionPaise: Long = 0L,
    val netAmountPaise: Long = 0L,
    val deliveredOrdersCount: Long = 0L,
    val status: String = PayoutStatus.PENDING.name,
    val utrRef: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: PayoutStatus get() = PayoutStatus.fromRaw(status)
    val payoutMethodEnum: PayoutMethod get() = PayoutMethod.fromRaw(payoutMethod)
}

fun restaurantOrderSalePaise(subtotalInr: Long): Long =
    subtotalInr.coerceAtLeast(0L) * 100L

fun isValidBankAccount(raw: String): Boolean {
    val digits = raw.trim()
    return digits.length in 9..18 && digits.all { it.isDigit() }
}

fun isValidIfsc(raw: String): Boolean {
    val clean = raw.trim().uppercase()
    return Regex("^[A-Z]{4}0[A-Z0-9]{6}$").matches(clean)
}
