package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class KhowaiBitesRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to continue.")

    fun isVerifiedOwnerAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
    }

    // --- User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection(USERS_COL).document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.GET, "$USERS_COL/$userId", userId)
            }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        phone: String? = null,
        defaultZone: ServiceZone = ServiceZone.KHOWAI,
        initialRole: AppRole = AppRole.CUSTOMER,
        applyRoleIfExisting: Boolean = false
    ): Result<Unit> = runFirestoreWrite(OperationType.WRITE, "$USERS_COL/${auth.currentUser?.uid ?: "unauth"}") {
        val uid = requireUserId()
        val ref = db.collection(USERS_COL).document(uid)
        val snap = ref.get().await()
        val safeRole = if (initialRole == AppRole.ADMIN && !isVerifiedOwnerAdmin()) {
            AppRole.CUSTOMER
        } else {
            initialRole
        }
        if (!snap.exists()) {
            val safeName = displayName.trim().ifBlank { "YummyHub User" }.take(80)
            // Rules forbid activeRole == ADMIN on create; start as CUSTOMER then promote if verified owner
            val createRole = if (safeRole == AppRole.ADMIN) AppRole.CUSTOMER else safeRole
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to safeName,
                "email" to email?.takeIf { it.isNotBlank() }?.take(120),
                "phone" to phone?.takeIf { it.isNotBlank() }?.take(20),
                "selectedZone" to defaultZone.label,
                "deliveryAddress" to defaultZone.defaultLandmark,
                "activeRole" to createRole.name,
                "riderOnline" to (createRole == AppRole.RIDER),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            ref.set(payload).await()
            if (safeRole == AppRole.ADMIN && isVerifiedOwnerAdmin()) {
                ref.update(
                    mapOf(
                        "activeRole" to AppRole.ADMIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } else {
            val updates = mutableMapOf<String, Any>()
            if (applyRoleIfExisting && (safeRole != AppRole.ADMIN || isVerifiedOwnerAdmin())) {
                updates["activeRole"] = safeRole.name
                if (safeRole == AppRole.RIDER) updates["riderOnline"] = true
            }
            val cleanPhone = phone?.takeIf { it.isNotBlank() }?.take(20)
            if (cleanPhone != null && snap.getString("phone").isNullOrBlank()) {
                updates["phone"] = cleanPhone
            }
            val cleanEmail = email?.takeIf { it.isNotBlank() }?.take(120)
            if (cleanEmail != null && snap.getString("email").isNullOrBlank()) {
                updates["email"] = cleanEmail
            }
            if (updates.isNotEmpty()) {
                updates["updatedAt"] = FieldValue.serverTimestamp()
                ref.update(updates).await()
            }
        }
    }

    suspend fun updateUserPreferences(
        zone: ServiceZone? = null,
        deliveryAddress: String? = null,
        phone: String? = null,
        activeRole: AppRole? = null,
        riderOnline: Boolean? = null,
        managedRestaurantId: String? = null,
        riderUpiId: String? = null,
        restaurantUpiId: String? = null,
        restaurantBankAccount: String? = null,
        restaurantBankIfsc: String? = null,
        restaurantAccountHolder: String? = null
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$USERS_COL/${auth.currentUser?.uid ?: "unauth"}") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (zone != null) updates["selectedZone"] = zone.label
        if (deliveryAddress != null) updates["deliveryAddress"] = deliveryAddress.trim().take(220)
        if (phone != null) updates["phone"] = phone.trim().take(20)
        if (activeRole != null && (activeRole != AppRole.ADMIN || isVerifiedOwnerAdmin())) {
            updates["activeRole"] = activeRole.name
        }
        if (riderOnline != null) updates["riderOnline"] = riderOnline
        if (managedRestaurantId != null) updates["managedRestaurantId"] = managedRestaurantId.take(80)
        if (riderUpiId != null) updates["riderUpiId"] = riderUpiId.trim().take(80)
        if (restaurantUpiId != null) updates["restaurantUpiId"] = restaurantUpiId.trim().take(80)
        if (restaurantBankAccount != null) updates["restaurantBankAccount"] = restaurantBankAccount.trim().take(24)
        if (restaurantBankIfsc != null) updates["restaurantBankIfsc"] = restaurantBankIfsc.trim().uppercase().take(15)
        if (restaurantAccountHolder != null) updates["restaurantAccountHolder"] = restaurantAccountHolder.trim().take(80)

        db.collection(USERS_COL).document(uid).update(updates).await()
    }

    // --- Real-Time Orders Streams ---

    fun observeCustomerOrders(userId: String): Flow<List<FoodOrder>> =
        db.collection(ORDERS_COL)
            .whereEqualTo("customerId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, ORDERS_COL, userId)
            }

    fun observeRestaurantOrders(ownerId: String): Flow<List<FoodOrder>> =
        db.collection(ORDERS_COL)
            .whereEqualTo("restaurantOwnerId", ownerId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, ORDERS_COL, ownerId)
            }

    fun observeReadyForPickupOrders(zone: ServiceZone, userId: String): Flow<List<FoodOrder>> =
        db.collection(ORDERS_COL)
            .whereEqualTo("status", OrderStatus.READY_FOR_PICKUP.name)
            .whereEqualTo("zone", zone.label)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, ORDERS_COL, userId)
            }

    fun observeRiderAssignedOrders(riderId: String): Flow<List<FoodOrder>> =
        db.collection(ORDERS_COL)
            .whereEqualTo("riderId", riderId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, ORDERS_COL, riderId)
            }

    fun observeAllOrdersForAdmin(adminUid: String): Flow<List<FoodOrder>> =
        db.collection(ORDERS_COL)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, ORDERS_COL, adminUid)
            }

    fun observeAllUsersForAdmin(adminUid: String): Flow<List<UserProfile>> =
        db.collection(USERS_COL)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, USERS_COL, adminUid)
            }

    fun observeOwnedRestaurantStatuses(ownerId: String): Flow<List<RestaurantStatusDoc>> =
        db.collection(RESTAURANT_STATUS_COL)
            .whereEqualTo("ownerId", ownerId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RestaurantStatusDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RESTAURANT_STATUS_COL, ownerId)
            }

    fun observeAllRestaurantStatusesForAdmin(adminUid: String): Flow<List<RestaurantStatusDoc>> =
        db.collection(RESTAURANT_STATUS_COL)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RestaurantStatusDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RESTAURANT_STATUS_COL, adminUid)
            }

    // --- Order Mutations ---

    suspend fun placeOrder(
        restaurant: Restaurant,
        cart: List<CartEntry>,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        customerLat: Double,
        customerLng: Double,
        subtotalInr: Int,
        deliveryFeeInr: Int,
        discountInr: Int,
        paymentMethod: PaymentMethod,
        paymentRef: String
    ): Result<String> {
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "$ORDERS_COL/$orderId"
        return try {
            val uid = requireUserId()
            require(cart.isNotEmpty()) { "Cart is empty." }
            val trimmedAddress = deliveryAddress.trim()
            require(trimmedAddress.length >= 3) { "Please enter a valid delivery address." }

            val itemCount = cart.sumOf { it.quantity }.coerceIn(1, 100)
            val summary = cart.joinToString(", ") { "${it.quantity}x ${it.item.name}" }.take(600)
            val total = (subtotalInr + deliveryFeeInr - discountInr).coerceAtLeast(1)
            val paymentStatus = if (paymentMethod == PaymentMethod.COD) {
                PaymentStatus.COD_PENDING.name
            } else {
                PaymentStatus.PAID.name
            }

            // Route order to the registered Restaurant Partner from /restaurant_status/{restaurantId};
            // otherwise leave unassigned so Admin can allot it cleanly (never self-own as customer).
            val registeredOwnerId = runCatching {
                db.collection(RESTAURANT_STATUS_COL)
                    .document(restaurant.id)
                    .get()
                    .await()
                    .getString("ownerId")
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "unassigned_${restaurant.id}"

            // Auto-allot an online rider in the same town right when the order is placed
            val onlineRider = runCatching {
                val ridersSnap = db.collection(ONLINE_RIDERS_COL)
                    .whereEqualTo("zone", restaurant.zone.label)
                    .whereEqualTo("online", true)
                    .get()
                    .await()
                val candidates = ridersSnap.documents.mapNotNull { doc ->
                    val rId = doc.getString("riderId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val rName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: "Delivery Partner"
                    rId to rName
                }
                val otherRiders = candidates.filter { it.first != uid }
                (otherRiders.ifEmpty { candidates }).randomOrNull()
            }.getOrNull()

            val payload = mutableMapOf<String, Any>(
                "customerId" to uid,
                "customerName" to customerName.trim().ifBlank { "Customer" }.take(80),
                "customerPhone" to customerPhone.trim().take(20),
                "deliveryAddress" to trimmedAddress.take(220),
                "customerLat" to customerLat.coerceIn(-90.0, 90.0),
                "customerLng" to customerLng.coerceIn(-180.0, 180.0),
                "zone" to restaurant.zone.label,
                "restaurantId" to restaurant.id,
                "restaurantName" to restaurant.name.take(100),
                "restaurantOwnerId" to registeredOwnerId,
                "restaurantLat" to restaurant.lat,
                "restaurantLng" to restaurant.lng,
                "itemsSummary" to summary,
                "itemCount" to itemCount.toLong(),
                "subtotalInr" to subtotalInr.toLong(),
                "deliveryFeeInr" to deliveryFeeInr.toLong(),
                "discountInr" to discountInr.toLong(),
                "totalInr" to total.toLong(),
                "paymentMethod" to paymentMethod.name,
                "paymentStatus" to paymentStatus,
                "paymentRef" to paymentRef.take(80),
                "status" to OrderStatus.PLACED.name,
                "estimatedMinutes" to restaurant.deliveryMins.coerceIn(5, 180).toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (onlineRider != null) {
                payload["riderId"] = onlineRider.first
                payload["riderName"] = onlineRider.second.take(80)
            }
            db.collection(ORDERS_COL).document(orderId).set(payload).await()
            Result.success(orderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderByRestaurant(
        order: FoodOrder,
        nextStatus: OrderStatus,
        rejectionReason: String? = null
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
        requireUserId()
        require(order.id.isNotBlank()) { "Order ID missing." }
        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (nextStatus == OrderStatus.REJECTED) {
            updates["rejectionReason"] = (rejectionReason?.trim()?.ifBlank { "Restaurant unavailable" }
                ?: "Restaurant unavailable").take(200)
            if (order.paymentStatusEnum == PaymentStatus.PAID) {
                updates["paymentStatus"] = PaymentStatus.REFUNDED.name
            }
        }
        db.collection(ORDERS_COL).document(order.id).update(updates).await()
    }

    suspend fun claimOrderAsRider(
        order: FoodOrder,
        riderName: String,
        initialLat: Double,
        initialLng: Double
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
        val uid = requireUserId()
        require(order.id.isNotBlank()) { "Order ID missing." }
        val updates = mapOf<String, Any>(
            "riderId" to uid,
            "riderName" to riderName.trim().ifBlank { "Delivery Partner" }.take(80),
            "status" to OrderStatus.OUT_FOR_DELIVERY.name,
            "riderLat" to initialLat.coerceIn(-90.0, 90.0),
            "riderLng" to initialLng.coerceIn(-180.0, 180.0),
            "riderHeading" to 0.0,
            "riderUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection(ORDERS_COL).document(order.id).update(updates).await()
    }

    suspend fun startAllottedDelivery(
        order: FoodOrder,
        initialLat: Double,
        initialLng: Double
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
        requireUserId()
        require(order.id.isNotBlank()) { "Order ID missing." }
        val updates = mapOf<String, Any>(
            "status" to OrderStatus.OUT_FOR_DELIVERY.name,
            "riderLat" to initialLat.coerceIn(-90.0, 90.0),
            "riderLng" to initialLng.coerceIn(-180.0, 180.0),
            "riderHeading" to 0.0,
            "riderUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection(ORDERS_COL).document(order.id).update(updates).await()
    }

    suspend fun pushRiderLocation(
        orderId: String,
        lat: Double,
        lng: Double,
        heading: Double = 0.0
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/$orderId") {
        requireUserId()
        require(orderId.isNotBlank()) { "Order ID missing." }
        val updates = mapOf<String, Any>(
            "riderLat" to lat.coerceIn(-90.0, 90.0),
            "riderLng" to lng.coerceIn(-180.0, 180.0),
            "riderHeading" to ((heading % 360.0) + 360.0) % 360.0,
            "riderUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection(ORDERS_COL).document(orderId).update(updates).await()
    }

    suspend fun markOrderDelivered(order: FoodOrder): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
            requireUserId()
            require(order.id.isNotBlank()) { "Order ID missing." }
            val updates = mapOf<String, Any>(
                "status" to OrderStatus.DELIVERED.name,
                "paymentStatus" to PaymentStatus.PAID.name,
                "riderLat" to order.customerLat,
                "riderLng" to order.customerLng,
                "riderUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(ORDERS_COL).document(order.id).update(updates).await()
        }

    suspend fun cancelOrderByCustomer(order: FoodOrder, reason: String = "Cancelled by customer"): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to OrderStatus.REJECTED.name,
                "rejectionReason" to reason.take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (order.paymentStatusEnum == PaymentStatus.PAID) {
                updates["paymentStatus"] = PaymentStatus.REFUNDED.name
            }
            db.collection(ORDERS_COL).document(order.id).update(updates).await()
        }

    // --- Admin Owner Override Controls ---

    suspend fun adminUpdateOrder(
        order: FoodOrder,
        nextStatus: OrderStatus,
        reason: String? = null,
        estimatedMinutes: Int? = null
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
        requireUserId()
        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (nextStatus == OrderStatus.REJECTED) {
            updates["rejectionReason"] = (reason?.ifBlank { "Resolved by Admin" } ?: "Resolved by Admin").take(200)
            if (order.paymentStatusEnum == PaymentStatus.PAID) {
                updates["paymentStatus"] = PaymentStatus.REFUNDED.name
            }
        } else if (nextStatus == OrderStatus.DELIVERED) {
            updates["paymentStatus"] = PaymentStatus.PAID.name
        }
        if (estimatedMinutes != null) {
            updates["estimatedMinutes"] = estimatedMinutes.coerceIn(5, 180).toLong()
        }
        db.collection(ORDERS_COL).document(order.id).update(updates).await()
    }

    suspend fun adminAllotOrder(
        order: FoodOrder,
        restaurantOwnerId: String?,
        riderId: String?,
        riderName: String?
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$ORDERS_COL/${order.id}") {
        requireUserId()
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!restaurantOwnerId.isNullOrBlank()) {
            updates["restaurantOwnerId"] = restaurantOwnerId.trim().take(128)
        }
        if (!riderId.isNullOrBlank()) {
            updates["riderId"] = riderId.trim().take(128)
            updates["riderName"] = riderName?.trim()?.ifBlank { "Delivery Partner" }?.take(80)
                ?: "Delivery Partner"
        }
        require(updates.size > 1) { "Select a restaurant partner or rider to allot." }
        db.collection(ORDERS_COL).document(order.id).update(updates).await()
    }

    suspend fun adminAssignRestaurantOwner(
        restaurant: Restaurant,
        ownerUid: String
    ): Result<Unit> = runFirestoreWrite(OperationType.WRITE, "$RESTAURANT_STATUS_COL/${restaurant.id}") {
        requireUserId()
        val cleanOwner = ownerUid.trim().take(128)
        require(cleanOwner.isNotBlank()) { "Select a partner account." }
        val ref = db.collection(RESTAURANT_STATUS_COL).document(restaurant.id)
        val snap = ref.get().await()
        if (snap.exists()) {
            ref.update(
                mapOf(
                    "ownerId" to cleanOwner,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "ownerId" to cleanOwner,
                    "restaurantId" to restaurant.id,
                    "zone" to restaurant.zone.label,
                    "acceptingOrders" to true,
                    "prepTimeMinutes" to restaurant.deliveryMins.coerceIn(5, 120).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun claimRestaurantForPartner(restaurant: Restaurant): Result<Unit> =
        runFirestoreWrite(OperationType.WRITE, "$RESTAURANT_STATUS_COL/${restaurant.id}") {
            val uid = requireUserId()
            val ref = db.collection(RESTAURANT_STATUS_COL).document(restaurant.id)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existingOwner = snap.getString("ownerId").orEmpty()
                if (existingOwner.isNotBlank() && existingOwner != uid && !isVerifiedOwnerAdmin()) {
                    throw IllegalStateException(
                        "${restaurant.name} is already linked to another partner account. Ask Admin to reassign it."
                    )
                }
                if (existingOwner.isBlank() || isVerifiedOwnerAdmin()) {
                    ref.update(
                        mapOf(
                            "ownerId" to uid,
                            "zone" to restaurant.zone.label,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else {
                ref.set(
                    mapOf(
                        "ownerId" to uid,
                        "restaurantId" to restaurant.id,
                        "zone" to restaurant.zone.label,
                        "acceptingOrders" to true,
                        "prepTimeMinutes" to restaurant.deliveryMins.coerceIn(5, 120).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.collection(USERS_COL).document(uid).update(
                mapOf(
                    "managedRestaurantId" to restaurant.id,
                    "selectedZone" to restaurant.zone.label,
                    "activeRole" to AppRole.RESTAURANT.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun upsertRestaurantStatus(
        restaurant: Restaurant,
        acceptingOrders: Boolean,
        prepTimeMinutes: Int = restaurant.deliveryMins
    ): Result<Unit> = runFirestoreWrite(OperationType.WRITE, "$RESTAURANT_STATUS_COL/${restaurant.id}") {
        val uid = requireUserId()
        val ref = db.collection(RESTAURANT_STATUS_COL).document(restaurant.id)
        val snap = ref.get().await()
        if (snap.exists()) {
            ref.update(
                mapOf(
                    "zone" to restaurant.zone.label,
                    "acceptingOrders" to acceptingOrders,
                    "prepTimeMinutes" to prepTimeMinutes.coerceIn(5, 120).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "ownerId" to uid,
                    "restaurantId" to restaurant.id,
                    "zone" to restaurant.zone.label,
                    "acceptingOrders" to acceptingOrders,
                    "prepTimeMinutes" to prepTimeMinutes.coerceIn(5, 120).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun runFirestoreWrite(
        op: OperationType,
        path: String,
        block: suspend () -> Unit
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    private fun logAndRethrowIfPureCancel(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ): Nothing {
        val root = unwrapFirestoreError(error) ?: throw error
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(root, op, path)
        }
        throw error
    }

    suspend fun syncOnlineRiderPresence(
        displayName: String,
        zone: ServiceZone,
        online: Boolean
    ): Result<Unit> = runFirestoreWrite(OperationType.WRITE, "$ONLINE_RIDERS_COL/${auth.currentUser?.uid ?: "unauth"}") {
        val uid = requireUserId()
        val payload = mapOf(
            "riderId" to uid,
            "displayName" to displayName.trim().ifBlank { "Delivery Partner" }.take(80),
            "zone" to zone.label,
            "online" to online,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection(ONLINE_RIDERS_COL).document(uid).set(payload).await()
    }

    // --- Rider Wallet & Admin 2% Commission Payouts ---

    fun observeRiderPayouts(riderId: String): Flow<List<RiderPayoutDoc>> =
        db.collection(RIDER_PAYOUTS_COL)
            .whereEqualTo("riderId", riderId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RiderPayoutDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RIDER_PAYOUTS_COL, riderId)
            }

    fun observeAllRiderPayoutsForAdmin(adminUid: String): Flow<List<RiderPayoutDoc>> =
        db.collection(RIDER_PAYOUTS_COL)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RiderPayoutDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RIDER_PAYOUTS_COL, adminUid)
            }

    suspend fun requestRiderUpiPayout(
        riderName: String,
        upiId: String,
        grossAmountPaise: Long,
        deliveredOrdersCount: Int
    ): Result<String> {
        val payoutId = "pay_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "$RIDER_PAYOUTS_COL/$payoutId"
        return try {
            val uid = requireUserId()
            val cleanUpi = upiId.trim()
            require(isValidUpiId(cleanUpi)) { "Enter a valid UPI ID (example: name@okaxis)." }
            require(grossAmountPaise >= 100L) { "Minimum withdrawal amount is ₹1." }

            val commissionPaise = calculateAdminCommissionPaise(grossAmountPaise)
            val netAmountPaise = grossAmountPaise - commissionPaise
            val payload = mapOf<String, Any>(
                "riderId" to uid,
                "riderName" to riderName.trim().ifBlank { "Delivery Partner" }.take(80),
                "upiId" to cleanUpi.take(80),
                "grossAmountPaise" to grossAmountPaise,
                "commissionPaise" to commissionPaise,
                "netAmountPaise" to netAmountPaise,
                "deliveredOrdersCount" to deliveredOrdersCount.coerceAtLeast(0).toLong(),
                "status" to PayoutStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(RIDER_PAYOUTS_COL).document(payoutId).set(payload).await()
            Result.success(payoutId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateRiderPayout(
        payout: RiderPayoutDoc,
        nextStatus: PayoutStatus,
        utrRef: String? = null
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$RIDER_PAYOUTS_COL/${payout.id}") {
        requireUserId()
        require(payout.id.isNotBlank()) { "Payout ID missing." }
        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanUtr = utrRef?.trim()?.take(80)
        if (!cleanUtr.isNullOrBlank()) {
            updates["utrRef"] = cleanUtr
        }
        db.collection(RIDER_PAYOUTS_COL).document(payout.id).update(updates).await()
    }

    // --- Restaurant Partner Wallet & Overall 2% Admin Commission Payouts ---

    fun observeRestaurantPayouts(ownerId: String): Flow<List<RestaurantPayoutDoc>> =
        db.collection(RESTAURANT_PAYOUTS_COL)
            .whereEqualTo("ownerId", ownerId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RestaurantPayoutDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RESTAURANT_PAYOUTS_COL, ownerId)
            }

    fun observeAllRestaurantPayoutsForAdmin(adminUid: String): Flow<List<RestaurantPayoutDoc>> =
        db.collection(RESTAURANT_PAYOUTS_COL)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RestaurantPayoutDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logAndRethrowIfPureCancel(error, OperationType.LIST, RESTAURANT_PAYOUTS_COL, adminUid)
            }

    suspend fun requestRestaurantPayout(
        ownerName: String,
        restaurantId: String,
        restaurantName: String,
        method: PayoutMethod,
        upiId: String?,
        accountHolder: String?,
        bankAccount: String?,
        bankIfsc: String?,
        grossAmountPaise: Long,
        deliveredOrdersCount: Int
    ): Result<String> {
        val payoutId = "rpay_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "$RESTAURANT_PAYOUTS_COL/$payoutId"
        return try {
            val uid = requireUserId()
            require(grossAmountPaise >= 100L) { "Minimum withdrawal amount is ₹1." }

            val destination: String
            val payload = mutableMapOf<String, Any>(
                "ownerId" to uid,
                "ownerName" to ownerName.trim().ifBlank { "Restaurant Partner" }.take(80),
                "restaurantId" to restaurantId.trim().take(80),
                "restaurantName" to restaurantName.trim().ifBlank { "Partner Kitchen" }.take(100),
                "payoutMethod" to method.name,
                "grossAmountPaise" to grossAmountPaise,
                "commissionPaise" to calculateAdminCommissionPaise(grossAmountPaise),
                "netAmountPaise" to (grossAmountPaise - calculateAdminCommissionPaise(grossAmountPaise)),
                "deliveredOrdersCount" to deliveredOrdersCount.coerceAtLeast(0).toLong(),
                "status" to PayoutStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (method == PayoutMethod.UPI) {
                val cleanUpi = upiId?.trim().orEmpty()
                require(isValidUpiId(cleanUpi)) { "Enter a valid UPI ID (example: kitchen@okaxis)." }
                destination = "UPI: $cleanUpi".take(140)
                payload["upiId"] = cleanUpi.take(80)
            } else {
                val cleanHolder = accountHolder?.trim().orEmpty()
                val cleanAcc = bankAccount?.trim().orEmpty()
                val cleanIfsc = bankIfsc?.trim()?.uppercase().orEmpty()
                require(cleanHolder.length >= 2) { "Enter the bank account holder name." }
                require(isValidBankAccount(cleanAcc)) { "Enter a valid bank account number (9–18 digits)." }
                require(isValidIfsc(cleanIfsc)) { "Enter a valid 11-character IFSC code (e.g. SBIN0001234)." }
                val maskedAcc = if (cleanAcc.length > 4) "XXXX${cleanAcc.takeLast(4)}" else cleanAcc
                destination = "A/C $maskedAcc ($cleanIfsc) • $cleanHolder".take(140)
                payload["accountHolder"] = cleanHolder.take(80)
                payload["bankAccount"] = cleanAcc.take(24)
                payload["bankIfsc"] = cleanIfsc.take(15)
            }
            payload["destination"] = destination

            db.collection(RESTAURANT_PAYOUTS_COL).document(payoutId).set(payload).await()
            Result.success(payoutId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateRestaurantPayout(
        payout: RestaurantPayoutDoc,
        nextStatus: PayoutStatus,
        utrRef: String? = null
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "$RESTAURANT_PAYOUTS_COL/${payout.id}") {
        requireUserId()
        require(payout.id.isNotBlank()) { "Payout ID missing." }
        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanUtr = utrRef?.trim()?.take(80)
        if (!cleanUtr.isNullOrBlank()) {
            updates["utrRef"] = cleanUtr
        }
        db.collection(RESTAURANT_PAYOUTS_COL).document(payout.id).update(updates).await()
    }

    companion object {
        const val USERS_COL = "users"
        const val ORDERS_COL = "orders"
        const val RESTAURANT_STATUS_COL = "restaurant_status"
        const val ONLINE_RIDERS_COL = "online_riders"
        const val RIDER_PAYOUTS_COL = "rider_payouts"
        const val RESTAURANT_PAYOUTS_COL = "restaurant_payouts"
        const val OWNER_ADMIN_EMAIL = "Tuhinkantik@gmail.com"
    }
}
