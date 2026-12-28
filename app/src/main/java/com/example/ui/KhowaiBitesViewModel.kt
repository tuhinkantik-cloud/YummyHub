package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppRole
import com.example.data.CartEntry
import com.example.data.CatalogData
import com.example.data.FoodOrder
import com.example.data.KhowaiBitesRepository
import com.example.data.MenuItem
import com.example.data.OrderStatus
import com.example.data.PaymentMethod
import com.example.data.PayoutMethod
import com.example.data.PayoutStatus
import com.example.data.Restaurant
import com.example.data.RestaurantPayoutDoc
import com.example.data.RestaurantStatusDoc
import com.example.data.RiderPayoutDoc
import com.example.data.ServiceZone
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.calculateAdminCommissionPaise
import com.example.data.formatPaiseInr
import com.example.data.isValidBankAccount
import com.example.data.isValidIfsc
import com.example.data.isValidUpiId
import com.example.data.unwrapFirestoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppEvent {
    data class Toast(val message: String, val isError: Boolean = false) : AppEvent
    data class RiderAlert(val order: FoodOrder) : AppEvent
    data class OrderPlaced(val orderId: String) : AppEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class KhowaiBitesViewModel(
    private val repository: KhowaiBitesRepository,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String?,
    val userPhone: String? = null,
    val initialPortalRole: AppRole? = null
) : ViewModel() {

    val isOwnerAdmin: Boolean = repository.isVerifiedOwnerAdmin()

    private val effectiveInitialRole: AppRole = when {
        initialPortalRole == AppRole.ADMIN && !isOwnerAdmin -> AppRole.ADMIN // Show access-denied Admin panel cleanly
        initialPortalRole != null -> initialPortalRole
        isOwnerAdmin -> AppRole.ADMIN
        else -> AppRole.CUSTOMER
    }

    private val _selectedZone = MutableStateFlow(ServiceZone.KHOWAI)
    val selectedZone: StateFlow<ServiceZone> = _selectedZone.asStateFlow()

    private val _activeRole = MutableStateFlow(effectiveInitialRole)
    val activeRole: StateFlow<AppRole> = _activeRole.asStateFlow()

    private var initialProfileRoleSynced = (initialPortalRole != null)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _cartRestaurant = MutableStateFlow<Restaurant?>(null)
    val cartRestaurant: StateFlow<Restaurant?> = _cartRestaurant.asStateFlow()

    private val _cartItems = MutableStateFlow<List<CartEntry>>(emptyList())
    val cartItems: StateFlow<List<CartEntry>> = _cartItems.asStateFlow()

    private val _appliedCoupon = MutableStateFlow<String?>(null)
    val appliedCoupon: StateFlow<String?> = _appliedCoupon.asStateFlow()

    private val _riderOnline = MutableStateFlow(true)
    val riderOnline: StateFlow<Boolean> = _riderOnline.asStateFlow()

    private val _simulatingOrderId = MutableStateFlow<String?>(null)
    val simulatingOrderId: StateFlow<String?> = _simulatingOrderId.asStateFlow()

    private val _busyOrderId = MutableStateFlow<String?>(null)
    val busyOrderId: StateFlow<String?> = _busyOrderId.asStateFlow()

    private val _selectedTrackingOrderId = MutableStateFlow<String?>(null)
    val selectedTrackingOrderId: StateFlow<String?> = _selectedTrackingOrderId.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val seenReadyOrderIds = mutableSetOf<String>()
    private var initialReadyLoadDone = false
    private val seenAssignedOrderIds = mutableSetOf<String>()
    private var initialAssignedLoadDone = false
    private var simulationJob: Job? = null

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { profile ->
                if (profile != null) {
                    val zone = ServiceZone.fromLabel(profile.selectedZone)
                    _selectedZone.value = zone
                    if (!initialProfileRoleSynced) {
                        val storedRole = AppRole.fromRaw(profile.activeRole)
                        _activeRole.value = if (storedRole == AppRole.ADMIN && !isOwnerAdmin) {
                            AppRole.CUSTOMER
                        } else {
                            storedRole
                        }
                        initialProfileRoleSynced = true
                    }
                    if (_activeRole.value == AppRole.RIDER) {
                        _riderOnline.value = profile.riderOnline
                        viewModelScope.launch {
                            repository.syncOnlineRiderPresence(
                                displayName = userDisplayName.ifBlank { "Delivery Partner" },
                                zone = zone,
                                online = profile.riderOnline
                            )
                        }
                    }
                }
                UiState.Success(profile)
            }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Profile stream error", root)
                emit(UiState.Error(root.message ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val customerOrdersState: StateFlow<UiState<List<FoodOrder>>> =
        repository.observeCustomerOrders(currentUserId)
            .map<List<FoodOrder>, UiState<List<FoodOrder>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Customer orders error", root)
                emit(UiState.Error(root.message ?: "Failed to load orders"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val restaurantOrdersState: StateFlow<UiState<List<FoodOrder>>> =
        repository.observeRestaurantOrders(currentUserId)
            .map<List<FoodOrder>, UiState<List<FoodOrder>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Restaurant orders error", root)
                emit(UiState.Error(root.message ?: "Failed to load restaurant orders"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val riderAvailableOrdersState: StateFlow<UiState<List<FoodOrder>>> =
        _selectedZone.flatMapLatest { zone ->
            repository.observeReadyForPickupOrders(zone, currentUserId)
                .map<List<FoodOrder>, UiState<List<FoodOrder>>> { orders ->
                    if (!initialReadyLoadDone) {
                        seenReadyOrderIds.addAll(orders.map { it.id })
                        initialReadyLoadDone = true
                    } else {
                        val fresh = orders.filter { it.id !in seenReadyOrderIds }
                        fresh.forEach { order ->
                            seenReadyOrderIds.add(order.id)
                            if (_activeRole.value == AppRole.RIDER && _riderOnline.value && order.riderId.isNullOrBlank()) {
                                _events.tryEmit(AppEvent.RiderAlert(order))
                            }
                        }
                    }
                    UiState.Success(orders)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Ready orders error", root)
                    emit(UiState.Error(root.message ?: "Failed to observe pickup alerts"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val riderAssignedOrdersState: StateFlow<UiState<List<FoodOrder>>> =
        repository.observeRiderAssignedOrders(currentUserId)
            .map<List<FoodOrder>, UiState<List<FoodOrder>>> { orders ->
                if (!initialAssignedLoadDone) {
                    seenAssignedOrderIds.addAll(orders.map { it.id })
                    initialAssignedLoadDone = true
                } else {
                    val fresh = orders.filter {
                        it.id !in seenAssignedOrderIds &&
                            it.statusEnum != OrderStatus.DELIVERED &&
                            it.statusEnum != OrderStatus.REJECTED
                    }
                    fresh.forEach { order ->
                        seenAssignedOrderIds.add(order.id)
                        if (_activeRole.value == AppRole.RIDER) {
                            _events.tryEmit(AppEvent.RiderAlert(order))
                        }
                    }
                }
                UiState.Success(orders)
            }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Rider assigned orders error", root)
                emit(UiState.Error(root.message ?: "Failed to load active deliveries"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminAllOrdersState: StateFlow<UiState<List<FoodOrder>>> =
        (if (isOwnerAdmin) {
            repository.observeAllOrdersForAdmin(currentUserId)
                .map<List<FoodOrder>, UiState<List<FoodOrder>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Admin orders error", root)
                    emit(UiState.Error(root.message ?: "Unable to load platform orders"))
                }
        } else {
            flowOf(UiState.Success(emptyList()))
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminUsersState: StateFlow<UiState<List<UserProfile>>> =
        (if (isOwnerAdmin) {
            repository.observeAllUsersForAdmin(currentUserId)
                .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Admin users error", root)
                    emit(UiState.Error(root.message ?: "Unable to load users"))
                }
        } else {
            flowOf(UiState.Success(emptyList()))
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val restaurantStatusesState: StateFlow<UiState<List<RestaurantStatusDoc>>> =
        (if (isOwnerAdmin) {
            repository.observeAllRestaurantStatusesForAdmin(currentUserId)
        } else {
            repository.observeOwnedRestaurantStatuses(currentUserId)
        })
            .map<List<RestaurantStatusDoc>, UiState<List<RestaurantStatusDoc>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Restaurant status stream error", root)
                emit(UiState.Error(root.message ?: "Failed to load restaurant status"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val riderPayoutsState: StateFlow<UiState<List<RiderPayoutDoc>>> =
        repository.observeRiderPayouts(currentUserId)
            .map<List<RiderPayoutDoc>, UiState<List<RiderPayoutDoc>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Rider payouts stream error", root)
                emit(UiState.Error(root.message ?: "Failed to load payout history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminPayoutsState: StateFlow<UiState<List<RiderPayoutDoc>>> =
        (if (isOwnerAdmin) {
            repository.observeAllRiderPayoutsForAdmin(currentUserId)
                .map<List<RiderPayoutDoc>, UiState<List<RiderPayoutDoc>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Admin payouts stream error", root)
                    emit(UiState.Error(root.message ?: "Unable to load rider payouts"))
                }
        } else {
            flowOf(UiState.Success(emptyList()))
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val restaurantPayoutsState: StateFlow<UiState<List<RestaurantPayoutDoc>>> =
        repository.observeRestaurantPayouts(currentUserId)
            .map<List<RestaurantPayoutDoc>, UiState<List<RestaurantPayoutDoc>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error) ?: throw error
                Log.w(TAG, "Restaurant payouts stream error", root)
                emit(UiState.Error(root.message ?: "Failed to load restaurant withdrawals"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminRestaurantPayoutsState: StateFlow<UiState<List<RestaurantPayoutDoc>>> =
        (if (isOwnerAdmin) {
            repository.observeAllRestaurantPayoutsForAdmin(currentUserId)
                .map<List<RestaurantPayoutDoc>, UiState<List<RestaurantPayoutDoc>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Admin restaurant payouts stream error", root)
                    emit(UiState.Error(root.message ?: "Unable to load restaurant payouts"))
                }
        } else {
            flowOf(UiState.Success(emptyList()))
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            val safeRole = if (initialPortalRole == AppRole.ADMIN && !isOwnerAdmin) {
                AppRole.CUSTOMER
            } else {
                initialPortalRole ?: effectiveInitialRole
            }
            repository.ensureUserProfile(
                displayName = userDisplayName.ifBlank { "YummyHub Guest" },
                email = userEmail,
                phone = userPhone,
                defaultZone = ServiceZone.KHOWAI,
                initialRole = safeRole,
                applyRoleIfExisting = (initialPortalRole != null)
            )
            if (safeRole == AppRole.RIDER) {
                _riderOnline.value = true
                repository.syncOnlineRiderPresence(
                    displayName = userDisplayName.ifBlank { "Delivery Partner" },
                    zone = _selectedZone.value,
                    online = true
                )
            }
        }
    }

    fun selectZone(zone: ServiceZone) {
        _selectedZone.value = zone
        initialReadyLoadDone = false
        viewModelScope.launch {
            repository.updateUserPreferences(zone = zone)
            if (_activeRole.value == AppRole.RIDER) {
                repository.syncOnlineRiderPresence(
                    displayName = userDisplayName.ifBlank { "Delivery Partner" },
                    zone = zone,
                    online = _riderOnline.value
                )
            }
        }
    }

    fun selectRole(role: AppRole) {
        if (role == AppRole.ADMIN && !isOwnerAdmin) {
            _events.tryEmit(AppEvent.Toast("Admin access is restricted to the verified owner account.", true))
            return
        }
        _activeRole.value = role
        viewModelScope.launch {
            repository.updateUserPreferences(activeRole = role)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun selectTrackingOrder(orderId: String?) {
        _selectedTrackingOrderId.value = orderId
    }

    fun setRiderOnline(online: Boolean) {
        _riderOnline.value = online
        viewModelScope.launch {
            repository.updateUserPreferences(riderOnline = online)
            repository.syncOnlineRiderPresence(
                displayName = userDisplayName.ifBlank { "Delivery Partner" },
                zone = _selectedZone.value,
                online = online
            )
        }
    }

    fun goOfflineBeforeSignOut(onDone: () -> Unit) {
        if (_activeRole.value != AppRole.RIDER) {
            onDone()
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.syncOnlineRiderPresence(
                    displayName = userDisplayName.ifBlank { "Delivery Partner" },
                    zone = _selectedZone.value,
                    online = false
                )
            }
            onDone()
        }
    }

    fun saveDeliveryInfo(address: String, phone: String) {
        viewModelScope.launch {
            val result = repository.updateUserPreferences(
                deliveryAddress = address,
                phone = phone
            )
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Delivery address saved"))
            }.onFailure {
                _events.tryEmit(AppEvent.Toast("Could not save address", true))
            }
        }
    }

    // --- Cart Management ---

    fun addToCart(restaurant: Restaurant, item: MenuItem) {
        val currentRest = _cartRestaurant.value
        if (currentRest != null && currentRest.id != restaurant.id) {
            _cartItems.value = listOf(CartEntry(item, 1))
            _cartRestaurant.value = restaurant
            _appliedCoupon.value = null
            _events.tryEmit(AppEvent.Toast("Cart updated for ${restaurant.name}"))
            return
        }
        _cartRestaurant.value = restaurant
        val list = _cartItems.value.toMutableList()
        val idx = list.indexOfFirst { it.item.id == item.id }
        if (idx >= 0) {
            val existing = list[idx]
            list[idx] = existing.copy(quantity = (existing.quantity + 1).coerceAtMost(20))
        } else {
            list.add(CartEntry(item, 1))
        }
        _cartItems.value = list
    }

    fun decrementCartItem(item: MenuItem) {
        val list = _cartItems.value.toMutableList()
        val idx = list.indexOfFirst { it.item.id == item.id }
        if (idx >= 0) {
            val nextQty = list[idx].quantity - 1
            if (nextQty <= 0) {
                list.removeAt(idx)
            } else {
                list[idx] = list[idx].copy(quantity = nextQty)
            }
        }
        _cartItems.value = list
        if (list.isEmpty()) {
            _cartRestaurant.value = null
            _appliedCoupon.value = null
        }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _cartRestaurant.value = null
        _appliedCoupon.value = null
    }

    fun applyCoupon(code: String) {
        val upper = code.trim().uppercase()
        val subtotal = cartSubtotal()
        when (upper) {
            "KHOWAI50" -> {
                if (subtotal >= 199) {
                    _appliedCoupon.value = upper
                    _events.tryEmit(AppEvent.Toast("Coupon KHOWAI50 applied! ₹50 saved"))
                } else {
                    _events.tryEmit(AppEvent.Toast("Add items worth ₹199+ to use KHOWAI50", true))
                }
            }
            "FIRSTBITE" -> {
                if (subtotal >= 149) {
                    _appliedCoupon.value = upper
                    _events.tryEmit(AppEvent.Toast("Coupon FIRSTBITE applied! ₹30 saved"))
                } else {
                    _events.tryEmit(AppEvent.Toast("Add items worth ₹149+ to use FIRSTBITE", true))
                }
            }
            else -> _events.tryEmit(AppEvent.Toast("Try code KHOWAI50 or FIRSTBITE", true))
        }
    }

    fun removeCoupon() {
        _appliedCoupon.value = null
    }

    fun cartSubtotal(): Int = _cartItems.value.sumOf { it.item.priceInr * it.quantity }

    fun cartDiscount(): Int {
        val subtotal = cartSubtotal()
        return when (_appliedCoupon.value) {
            "KHOWAI50" -> if (subtotal >= 199) 50 else 0
            "FIRSTBITE" -> if (subtotal >= 149) 30 else 0
            else -> 0
        }
    }

    fun cartDeliveryFee(): Int {
        val rest = _cartRestaurant.value ?: return 0
        return if (cartSubtotal() >= 299) 0 else rest.deliveryFeeInr
    }

    fun cartTotal(): Int = (cartSubtotal() + cartDeliveryFee() - cartDiscount()).coerceAtLeast(0)

    fun reorderFromHistory(order: FoodOrder) {
        val rest = CatalogData.findById(order.restaurantId)
        if (rest == null) {
            _events.tryEmit(AppEvent.Toast("Restaurant is currently unavailable", true))
            return
        }
        _selectedZone.value = rest.zone
        _cartRestaurant.value = rest
        val firstItem = rest.menu.firstOrNull()
        if (firstItem != null) {
            _cartItems.value = listOf(CartEntry(firstItem, 1))
            _events.tryEmit(AppEvent.Toast("Added ${firstItem.name} from ${rest.name}"))
        }
    }

    // --- Order Placement & Role Actions ---

    fun placeOrder(
        deliveryAddress: String,
        phone: String,
        paymentMethod: PaymentMethod,
        paymentRef: String
    ) {
        val restaurant = _cartRestaurant.value ?: return
        val items = _cartItems.value
        if (items.isEmpty()) return

        val subtotal = cartSubtotal()
        val deliveryFee = cartDeliveryFee()
        val discount = cartDiscount()

        // Slight offset around restaurant within same town so tracking route is visible
        val customerLat = restaurant.zone.centerLat - 0.0032
        val customerLng = restaurant.zone.centerLng - 0.0028

        viewModelScope.launch {
            _busyOrderId.value = "checkout"
            val result = repository.placeOrder(
                restaurant = restaurant,
                cart = items,
                customerName = userDisplayName.ifBlank { "YummyHub Customer" },
                customerPhone = phone,
                deliveryAddress = deliveryAddress,
                customerLat = customerLat,
                customerLng = customerLng,
                subtotalInr = subtotal,
                deliveryFeeInr = deliveryFee,
                discountInr = discount,
                paymentMethod = paymentMethod,
                paymentRef = paymentRef
            )
            _busyOrderId.value = null
            result.onSuccess { orderId ->
                clearCart()
                _selectedTrackingOrderId.value = orderId
                _events.tryEmit(AppEvent.OrderPlaced(orderId))
                _events.tryEmit(AppEvent.Toast("Order placed successfully!"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Failed to place order", true))
            }
        }
    }

    fun restaurantAdvanceOrder(order: FoodOrder, nextStatus: OrderStatus, rejectionReason: String? = null) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val result = repository.updateOrderByRestaurant(order, nextStatus, rejectionReason)
            _busyOrderId.value = null
            result.onSuccess {
                val msg = when (nextStatus) {
                    OrderStatus.ACCEPTED -> "Order accepted! Kitchen notified."
                    OrderStatus.PREPARING -> "Cooking started."
                    OrderStatus.READY_FOR_PICKUP -> "Marked ready! Riders alerted."
                    OrderStatus.REJECTED -> "Order rejected & refunded if paid."
                    else -> "Order updated."
                }
                _events.tryEmit(AppEvent.Toast(msg))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Action failed", true))
            }
        }
    }

    fun claimDelivery(order: FoodOrder, currentLat: Double?, currentLng: Double?) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val lat = currentLat ?: order.restaurantLat
            val lng = currentLng ?: order.restaurantLng
            val result = repository.claimOrderAsRider(
                order = order,
                riderName = userDisplayName.ifBlank { "YummyHub Rider" },
                initialLat = lat,
                initialLng = lng
            )
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Pickup accepted! Share live GPS on route."))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not claim delivery", true))
            }
        }
    }

    fun pushRiderGpsPoint(orderId: String, lat: Double, lng: Double, heading: Double) {
        viewModelScope.launch {
            repository.pushRiderLocation(orderId, lat, lng, heading)
        }
    }

    fun startSimulatedRoute(order: FoodOrder) {
        stopSimulatedRoute()
        _simulatingOrderId.value = order.id
        simulationJob = viewModelScope.launch {
            try {
                val steps = 16
                val startLat = order.riderLat ?: order.restaurantLat
                val startLng = order.riderLng ?: order.restaurantLng
                val endLat = order.customerLat
                val endLng = order.customerLng
                for (i in 1..steps) {
                    val t = i.toDouble() / steps
                    val lat = startLat + (endLat - startLat) * t
                    val lng = startLng + (endLng - startLng) * t
                    val heading = com.example.util.GeoUtils.calculateBearing(startLat, startLng, endLat, endLng)
                    repository.pushRiderLocation(order.id, lat, lng, heading)
                    delay(2000L)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _simulatingOrderId.value = null
            }
        }
    }

    fun stopSimulatedRoute() {
        simulationJob?.cancel()
        simulationJob = null
        _simulatingOrderId.value = null
    }

    fun markDelivered(order: FoodOrder) {
        stopSimulatedRoute()
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val result = repository.markOrderDelivered(order)
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Delivered! Great job."))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not mark delivered", true))
            }
        }
    }

    fun cancelOrder(order: FoodOrder) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val result = repository.cancelOrderByCustomer(order)
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Order cancelled"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Cannot cancel order", true))
            }
        }
    }

    fun toggleRestaurantOpen(restaurant: Restaurant, accepting: Boolean) {
        viewModelScope.launch {
            val result = repository.upsertRestaurantStatus(restaurant, accepting)
            result.onSuccess {
                val label = if (accepting) "now accepting orders" else "paused"
                _events.tryEmit(AppEvent.Toast("${restaurant.name} is $label"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Update failed", true))
            }
        }
    }

    fun claimRestaurantForPartner(restaurant: Restaurant) {
        viewModelScope.launch {
            _busyOrderId.value = "link_${restaurant.id}"
            val result = repository.claimRestaurantForPartner(restaurant)
            _busyOrderId.value = null
            result.onSuccess {
                _selectedZone.value = restaurant.zone
                _events.tryEmit(AppEvent.Toast("${restaurant.name} linked! Customer orders will route to your kitchen."))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not link restaurant", true))
            }
        }
    }

    fun startAllottedDelivery(order: FoodOrder, currentLat: Double?, currentLng: Double?) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val lat = currentLat ?: order.restaurantLat
            val lng = currentLng ?: order.restaurantLng
            val result = repository.startAllottedDelivery(order, lat, lng)
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Order picked up! Share live GPS on route."))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not start pickup", true))
            }
        }
    }

    fun adminOverrideOrder(order: FoodOrder, nextStatus: OrderStatus, reason: String? = null) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val result = repository.adminUpdateOrder(order, nextStatus, reason)
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Admin updated #${order.id.takeLast(5).uppercase()} → ${nextStatus.label}"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Admin action failed", true))
            }
        }
    }

    fun adminAllotOrder(
        order: FoodOrder,
        restaurantOwnerId: String?,
        riderId: String?,
        riderName: String?
    ) {
        viewModelScope.launch {
            _busyOrderId.value = order.id
            val result = repository.adminAllotOrder(order, restaurantOwnerId, riderId, riderName)
            _busyOrderId.value = null
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Order #${order.id.takeLast(5).uppercase()} allotted successfully!"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Allotment failed", true))
            }
        }
    }

    fun adminAssignRestaurantOwner(restaurant: Restaurant, ownerUid: String, ownerName: String) {
        viewModelScope.launch {
            val result = repository.adminAssignRestaurantOwner(restaurant, ownerUid)
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("${restaurant.name} assigned to $ownerName"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Assignment failed", true))
            }
        }
    }

    fun saveRiderUpi(upiId: String) {
        val clean = upiId.trim()
        if (!isValidUpiId(clean)) {
            _events.tryEmit(AppEvent.Toast("Enter a valid UPI ID (e.g. name@okaxis)", true))
            return
        }
        viewModelScope.launch {
            val result = repository.updateUserPreferences(riderUpiId = clean)
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("UPI ID saved for bank transfers"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not save UPI ID", true))
            }
        }
    }

    fun requestRiderWithdrawal(upiId: String, grossAmountPaise: Long, deliveredCount: Int) {
        val clean = upiId.trim()
        if (!isValidUpiId(clean)) {
            _events.tryEmit(AppEvent.Toast("Please add a valid UPI ID first", true))
            return
        }
        if (grossAmountPaise < 100L) {
            _events.tryEmit(AppEvent.Toast("Minimum withdrawal is ₹1", true))
            return
        }
        viewModelScope.launch {
            _busyOrderId.value = "rider_payout"
            repository.updateUserPreferences(riderUpiId = clean)
            val result = repository.requestRiderUpiPayout(
                riderName = userDisplayName.ifBlank { "Delivery Partner" },
                upiId = clean,
                grossAmountPaise = grossAmountPaise,
                deliveredOrdersCount = deliveredCount
            )
            _busyOrderId.value = null
            result.onSuccess {
                val comm = (grossAmountPaise * 2L) / 100L
                val net = grossAmountPaise - comm
                _events.tryEmit(
                    AppEvent.Toast("Transfer request sent: ${formatPaiseInr(net)} net to $clean (2% ${formatPaiseInr(comm)} → Admin wallet)")
                )
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Transfer request failed", true))
            }
        }
    }

    fun adminSettlePayout(payout: RiderPayoutDoc, nextStatus: PayoutStatus, utrRef: String? = null) {
        viewModelScope.launch {
            _busyOrderId.value = payout.id
            val result = repository.adminUpdateRiderPayout(payout, nextStatus, utrRef)
            _busyOrderId.value = null
            result.onSuccess {
                val msg = if (nextStatus == PayoutStatus.PAID) {
                    "Marked Paid: ${formatPaiseInr(payout.netAmountPaise)} to ${payout.upiId}"
                } else {
                    "Payout rejected — balance restored to rider wallet"
                }
                _events.tryEmit(AppEvent.Toast(msg))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Payout update failed", true))
            }
        }
    }

    fun saveRestaurantUpi(upiId: String) {
        val clean = upiId.trim()
        if (!isValidUpiId(clean)) {
            _events.tryEmit(AppEvent.Toast("Enter a valid UPI ID (e.g. kitchen@okaxis)", true))
            return
        }
        viewModelScope.launch {
            val result = repository.updateUserPreferences(restaurantUpiId = clean)
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Restaurant UPI ID saved for withdrawals"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not save UPI ID", true))
            }
        }
    }

    fun saveRestaurantBank(holder: String, account: String, ifsc: String) {
        val cleanHolder = holder.trim()
        val cleanAcc = account.trim()
        val cleanIfsc = ifsc.trim().uppercase()
        if (cleanHolder.length < 2) {
            _events.tryEmit(AppEvent.Toast("Enter account holder name", true))
            return
        }
        if (!isValidBankAccount(cleanAcc)) {
            _events.tryEmit(AppEvent.Toast("Enter a valid bank account number (9–18 digits)", true))
            return
        }
        if (!isValidIfsc(cleanIfsc)) {
            _events.tryEmit(AppEvent.Toast("Enter a valid IFSC code (e.g. SBIN0001234)", true))
            return
        }
        viewModelScope.launch {
            val result = repository.updateUserPreferences(
                restaurantAccountHolder = cleanHolder,
                restaurantBankAccount = cleanAcc,
                restaurantBankIfsc = cleanIfsc
            )
            result.onSuccess {
                _events.tryEmit(AppEvent.Toast("Bank account saved for withdrawals"))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Could not save bank details", true))
            }
        }
    }

    fun requestRestaurantWithdrawal(
        restaurantId: String,
        restaurantName: String,
        method: PayoutMethod,
        upiId: String?,
        accountHolder: String?,
        bankAccount: String?,
        bankIfsc: String?,
        grossAmountPaise: Long,
        deliveredCount: Int
    ) {
        if (grossAmountPaise < 100L) {
            _events.tryEmit(AppEvent.Toast("Minimum withdrawal is ₹1", true))
            return
        }
        if (method == PayoutMethod.UPI && !isValidUpiId(upiId.orEmpty())) {
            _events.tryEmit(AppEvent.Toast("Please enter a valid UPI ID", true))
            return
        }
        if (method == PayoutMethod.BANK) {
            if (accountHolder.orEmpty().trim().length < 2 ||
                !isValidBankAccount(bankAccount.orEmpty()) ||
                !isValidIfsc(bankIfsc.orEmpty())
            ) {
                _events.tryEmit(AppEvent.Toast("Please check account holder, account number & IFSC", true))
                return
            }
        }
        viewModelScope.launch {
            _busyOrderId.value = "restaurant_payout"
            if (method == PayoutMethod.UPI) {
                repository.updateUserPreferences(restaurantUpiId = upiId!!.trim())
            } else {
                repository.updateUserPreferences(
                    restaurantAccountHolder = accountHolder!!.trim(),
                    restaurantBankAccount = bankAccount!!.trim(),
                    restaurantBankIfsc = bankIfsc!!.trim().uppercase()
                )
            }
            val result = repository.requestRestaurantPayout(
                ownerName = userDisplayName.ifBlank { "Restaurant Partner" },
                restaurantId = restaurantId,
                restaurantName = restaurantName,
                method = method,
                upiId = upiId,
                accountHolder = accountHolder,
                bankAccount = bankAccount,
                bankIfsc = bankIfsc,
                grossAmountPaise = grossAmountPaise,
                deliveredOrdersCount = deliveredCount
            )
            _busyOrderId.value = null
            result.onSuccess {
                val comm = calculateAdminCommissionPaise(grossAmountPaise)
                val net = grossAmountPaise - comm
                val targetLabel = if (method == PayoutMethod.UPI) upiId!!.trim() else "Bank A/C ****${bankAccount!!.trim().takeLast(4)}"
                _events.tryEmit(
                    AppEvent.Toast("Withdrawal requested: ${formatPaiseInr(net)} net → $targetLabel (2% ${formatPaiseInr(comm)} → Admin wallet)")
                )
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Withdrawal request failed", true))
            }
        }
    }

    fun adminSettleRestaurantPayout(
        payout: RestaurantPayoutDoc,
        nextStatus: PayoutStatus,
        utrRef: String? = null
    ) {
        viewModelScope.launch {
            _busyOrderId.value = payout.id
            val result = repository.adminUpdateRestaurantPayout(payout, nextStatus, utrRef)
            _busyOrderId.value = null
            result.onSuccess {
                val msg = if (nextStatus == PayoutStatus.PAID) {
                    "Restaurant Payout Paid: ${formatPaiseInr(payout.netAmountPaise)} → ${payout.restaurantName}"
                } else {
                    "Withdrawal rejected — balance restored to restaurant wallet"
                }
                _events.tryEmit(AppEvent.Toast(msg))
            }.onFailure { err ->
                _events.tryEmit(AppEvent.Toast(err.localizedMessage ?: "Payout update failed", true))
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSimulatedRoute()
    }

    companion object {
        private const val TAG = "KhowaiBitesVM"
    }
}
