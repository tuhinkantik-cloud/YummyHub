package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.AppRole
import com.example.data.FoodOrder
import com.example.data.KhowaiBitesRepository
import com.example.data.OrderStatus
import com.example.data.Restaurant
import com.example.data.UiState
import com.example.ui.AppEvent
import com.example.ui.AuthScreen
import com.example.ui.KhowaiBitesViewModel
import com.example.ui.components.AiAssistantBottomSheet
import com.example.ui.components.FoodAsyncImage
import com.example.ui.components.ZonePickerBottomSheet
import com.example.ui.components.ZoneSelectorPill
import com.example.ui.screens.AdminOwnerScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.RestaurantDetailScreen
import com.example.ui.screens.RestaurantPartnerScreen
import com.example.ui.screens.RiderDeliveryScreen
import com.example.ui.screens.RoleSelectionScreen
import com.example.ui.theme.KhowaiBitesTheme
import com.example.util.DeliveryNotificationHelper
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before Compose UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        DeliveryNotificationHelper.ensureChannels(this)
        setContent {
            KhowaiBitesTheme {
                AppRoot()
            }
        }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector, val testTag: String) {
    HOME("Order", Icons.Rounded.Home, "nav_home"),
    ORDERS("Track", Icons.Rounded.ReceiptLong, "nav_orders"),
    PARTNER("Partner", Icons.Rounded.Storefront, "nav_partner"),
    RIDER("Rider", Icons.Rounded.DeliveryDining, "nav_rider"),
    ADMIN("Admin", Icons.Rounded.AdminPanelSettings, "nav_admin")
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }
    if (!isFirebaseReady) {
        FirebaseConfigMissingScreen()
        return
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var selectedPortalRole by remember { mutableStateOf<AppRole?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser == null) {
                selectedPortalRole = null
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val rootScope = rememberCoroutineScope()

    if (user == null) {
        AuthScreen(
            onAuthSuccess = { chosenRole ->
                selectedPortalRole = chosenRole
                currentUser = Firebase.auth.currentUser
            }
        )
    } else if (selectedPortalRole == null) {
        val isVerifiedOwner = user.isEmailVerified &&
            user.email.equals(KhowaiBitesRepository.OWNER_ADMIN_EMAIL, ignoreCase = true)
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: user.phoneNumber?.takeIf { it.isNotBlank() }
            ?: "YummyHub User"
        val contactLabel = user.email?.takeIf { it.isNotBlank() }
            ?: user.phoneNumber?.takeIf { it.isNotBlank() }
            ?: "Signed in"
        RoleSelectionScreen(
            displayName = displayName,
            contactLabel = contactLabel,
            isOwnerAdmin = isVerifiedOwner,
            onSelectRole = { role ->
                selectedPortalRole = role
            },
            onLogout = {
                selectedPortalRole = null
                signOutUser(credentialManager, rootScope)
            }
        )
    } else {
        key(user.uid, selectedPortalRole?.name ?: "auto") {
            val viewModel: KhowaiBitesViewModel = viewModel(
                key = "${user.uid}_${selectedPortalRole?.name ?: "auto"}",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        KhowaiBitesViewModel(
                            repository = KhowaiBitesRepository(db),
                            currentUserId = user.uid,
                            userDisplayName = user.displayName?.takeIf { it.isNotBlank() }
                                ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                                ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                                ?: "YummyHub User",
                            userEmail = user.email,
                            userPhone = user.phoneNumber,
                            initialPortalRole = selectedPortalRole
                        )
                    }
                }
            )
            MainAuthenticatedShell(
                viewModel = viewModel,
                onSwitchPortal = {
                    viewModel.stopSimulatedRoute()
                    viewModel.goOfflineBeforeSignOut {
                        selectedPortalRole = null
                    }
                },
                onOpenAdmin = {
                    if (viewModel.isOwnerAdmin) {
                        viewModel.stopSimulatedRoute()
                        viewModel.goOfflineBeforeSignOut {
                            selectedPortalRole = AppRole.ADMIN
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun FirebaseConfigMissingScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FoodAsyncImage(
                resId = R.drawable.ic_yummyhub_logo,
                contentDescription = "YummyHub logo",
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.size(20.dp))
            Text(
                text = "YummyHub Setup Needed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = "This APK was built without app/google-services.json, so Firebase Sign-In and live orders cannot connect yet. Add your GOOGLE_SERVICES_JSON secret in GitHub and rebuild the APK.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun MainAuthenticatedShell(
    viewModel: KhowaiBitesViewModel,
    onSwitchPortal: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedZone by viewModel.selectedZone.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val cartRestaurant by viewModel.cartRestaurant.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val appliedCoupon by viewModel.appliedCoupon.collectAsStateWithLifecycle()
    val riderOnline by viewModel.riderOnline.collectAsStateWithLifecycle()
    val simulatingOrderId by viewModel.simulatingOrderId.collectAsStateWithLifecycle()
    val busyOrderId by viewModel.busyOrderId.collectAsStateWithLifecycle()
    val selectedTrackingOrderId by viewModel.selectedTrackingOrderId.collectAsStateWithLifecycle()

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val customerOrdersState by viewModel.customerOrdersState.collectAsStateWithLifecycle()
    val restaurantOrdersState by viewModel.restaurantOrdersState.collectAsStateWithLifecycle()
    val riderAvailableState by viewModel.riderAvailableOrdersState.collectAsStateWithLifecycle()
    val riderAssignedState by viewModel.riderAssignedOrdersState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminAllOrdersState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminPayoutsState by viewModel.adminPayoutsState.collectAsStateWithLifecycle()
    val adminRestaurantPayoutsState by viewModel.adminRestaurantPayoutsState.collectAsStateWithLifecycle()
    val riderPayoutsState by viewModel.riderPayoutsState.collectAsStateWithLifecycle()
    val restaurantPayoutsState by viewModel.restaurantPayoutsState.collectAsStateWithLifecycle()
    val restaurantStatusesState by viewModel.restaurantStatusesState.collectAsStateWithLifecycle()

    val visibleTabs = remember(activeRole) {
        when (activeRole) {
            AppRole.CUSTOMER -> listOf(MainTab.HOME, MainTab.ORDERS)
            AppRole.RESTAURANT -> listOf(MainTab.PARTNER)
            AppRole.RIDER -> listOf(MainTab.RIDER)
            AppRole.ADMIN -> listOf(MainTab.ADMIN)
        }
    }

    var currentTab by remember(activeRole) { mutableStateOf(visibleTabs.first()) }
    var showZonePicker by remember { mutableStateOf(false) }
    var showAiAssistant by remember { mutableStateOf(false) }
    var openedRestaurant by remember { mutableStateOf<Restaurant?>(null) }
    var showCheckout by remember { mutableStateOf(false) }

    LaunchedEffect(visibleTabs) {
        if (currentTab !in visibleTabs) {
            currentTab = visibleTabs.first()
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val customerOrders = (customerOrdersState as? UiState.Success)?.data.orEmpty()
    val restaurantOrders = (restaurantOrdersState as? UiState.Success)?.data.orEmpty()
    val restaurantPayouts = (restaurantPayoutsState as? UiState.Success)?.data.orEmpty()
    val riderAvailable = (riderAvailableState as? UiState.Success)?.data.orEmpty()
    val riderAssigned = (riderAssignedState as? UiState.Success)?.data.orEmpty()
    val riderPayouts = (riderPayoutsState as? UiState.Success)?.data.orEmpty()
    val adminOrders = (adminOrdersState as? UiState.Success)?.data.orEmpty()
    val adminUsers = (adminUsersState as? UiState.Success)?.data.orEmpty()
    val adminPayouts = (adminPayoutsState as? UiState.Success)?.data.orEmpty()
    val adminRestaurantPayouts = (adminRestaurantPayoutsState as? UiState.Success)?.data.orEmpty()
    val restaurantStatusMap = ((restaurantStatusesState as? UiState.Success)?.data.orEmpty())
        .associateBy { it.restaurantId }

    val activeOrder: FoodOrder? = customerOrders.firstOrNull {
        it.statusEnum != OrderStatus.DELIVERED && it.statusEnum != OrderStatus.REJECTED
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Toast -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is AppEvent.RiderAlert -> {
                    val order = event.order
                    val payout = order.deliveryFeeInr.toInt().coerceAtLeast(25) + 15
                    if (order.statusEnum == OrderStatus.READY_FOR_PICKUP) {
                        DeliveryNotificationHelper.showRiderReadyNotification(
                            context = context,
                            orderId = order.id,
                            restaurantName = order.restaurantName,
                            zoneName = order.zone,
                            payoutInr = payout
                        )
                        snackbarHostState.showSnackbar("Rider Alert: Pickup ready at ${order.restaurantName} (${order.zone})")
                    } else {
                        DeliveryNotificationHelper.showOrderStatusNotification(
                            context = context,
                            orderId = order.id,
                            title = "New Order Allotted! (₹$payout)",
                            body = "${order.restaurantName} (${order.zone}) → ${order.deliveryAddress}. Waiting for kitchen acceptance."
                        )
                        snackbarHostState.showSnackbar("New order allotted: ${order.restaurantName} (${order.zone}) • Earn ₹$payout")
                    }
                }
                is AppEvent.OrderPlaced -> {
                    showCheckout = false
                    openedRestaurant = null
                    currentTab = MainTab.ORDERS
                    DeliveryNotificationHelper.showOrderStatusNotification(
                        context = context,
                        orderId = event.orderId,
                        title = "Order Confirmed!",
                        body = "Order #${event.orderId.takeLast(5).uppercase()} sent to kitchen. Track live status in Track tab."
                    )
                }
            }
        }
    }

    // Full-screen secondary overlays (Checkout / Restaurant Detail)
    val detailRest = openedRestaurant
    if (showCheckout && cartRestaurant != null) {
        CheckoutScreen(
            restaurant = cartRestaurant!!,
            cartItems = cartItems,
            subtotalInr = viewModel.cartSubtotal(),
            deliveryFeeInr = viewModel.cartDeliveryFee(),
            discountInr = viewModel.cartDiscount(),
            totalInr = viewModel.cartTotal(),
            appliedCoupon = appliedCoupon,
            defaultAddress = profile?.deliveryAddress.orEmpty(),
            defaultPhone = profile?.phone.orEmpty(),
            isSubmitting = busyOrderId == "checkout",
            onBack = { showCheckout = false },
            onAddItem = { item -> viewModel.addToCart(cartRestaurant!!, item) },
            onDecrementItem = { item -> viewModel.decrementCartItem(item) },
            onClearCart = { viewModel.clearCart() },
            onApplyCoupon = { viewModel.applyCoupon(it) },
            onRemoveCoupon = { viewModel.removeCoupon() },
            onConfirmOrder = { addr, phone, method, ref ->
                viewModel.placeOrder(addr, phone, method, ref)
            }
        )
        return
    }

    if (detailRest != null) {
        val isOpen = restaurantStatusMap[detailRest.id]?.acceptingOrders ?: true
        val matchingCartItems = if (cartRestaurant?.id == detailRest.id) cartItems else emptyList()
        RestaurantDetailScreen(
            restaurant = detailRest,
            cartItems = matchingCartItems,
            acceptingOrders = isOpen,
            onBack = { openedRestaurant = null },
            onAddItem = { item -> viewModel.addToCart(detailRest, item) },
            onDecrementItem = { item -> viewModel.decrementCartItem(item) },
            onOpenCart = { showCheckout = true }
        )
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .statusBarsPadding()
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            FoodAsyncImage(
                                resId = R.drawable.ic_yummyhub_logo,
                                contentDescription = "YummyHub logo",
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "YummyHub",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = when (activeRole) {
                                        AppRole.CUSTOMER -> "Customer"
                                        AppRole.RESTAURANT -> "Restaurant Panel"
                                        AppRole.RIDER -> "Rider Panel"
                                        AppRole.ADMIN -> "Owner Admin"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            if (activeRole != AppRole.ADMIN) {
                                Spacer(Modifier.width(8.dp))
                                ZoneSelectorPill(
                                    zone = selectedZone,
                                    onClick = { showZonePicker = true }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (viewModel.isOwnerAdmin && activeRole != AppRole.ADMIN) {
                                IconButton(
                                    onClick = onOpenAdmin,
                                    modifier = Modifier.testTag("top_bar_hidden_admin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Open Admin Control Tower",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSwitchPortal,
                                modifier = Modifier.testTag("top_bar_switch_role_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Switch role",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showAiAssistant = true },
                                modifier = Modifier.testTag("top_bar_ai_assistant_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Open AI Assistant",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.stopSimulatedRoute()
                                    viewModel.goOfflineBeforeSignOut {
                                        signOutUser(credentialManager, scope)
                                    }
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Logout",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail && visibleTabs.size > 1) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        visibleTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(22.dp))
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && visibleTabs.size > 1) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        visibleTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        MainTab.HOME -> CustomerHomeScreen(
                            selectedZone = selectedZone,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            cartRestaurant = cartRestaurant,
                            cartItems = cartItems,
                            activeOrder = activeOrder,
                            restaurantStatuses = restaurantStatusMap,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onCategorySelect = viewModel::selectCategory,
                            onRestaurantClick = { openedRestaurant = it },
                            onOpenCart = { showCheckout = true },
                            onTrackOrderClick = { order ->
                                viewModel.selectTrackingOrder(order.id)
                                currentTab = MainTab.ORDERS
                            },
                            onApplyPromo = viewModel::applyCoupon
                        )
                        MainTab.ORDERS -> OrdersScreen(
                            orders = customerOrders,
                            selectedOrderId = selectedTrackingOrderId,
                            onSelectOrder = viewModel::selectTrackingOrder,
                            onCancelOrder = viewModel::cancelOrder,
                            onReorder = {
                                viewModel.reorderFromHistory(it)
                                if (viewModel.cartRestaurant.value != null) {
                                    showCheckout = true
                                }
                            },
                            onBrowseRestaurants = { currentTab = MainTab.HOME }
                        )
                        MainTab.PARTNER -> RestaurantPartnerScreen(
                            selectedZone = selectedZone,
                            currentUserId = viewModel.currentUserId,
                            managedRestaurantId = profile?.managedRestaurantId,
                            orders = restaurantOrders,
                            payouts = restaurantPayouts,
                            savedUpiId = profile?.restaurantUpiId,
                            savedAccountHolder = profile?.restaurantAccountHolder,
                            savedBankAccount = profile?.restaurantBankAccount,
                            savedBankIfsc = profile?.restaurantBankIfsc,
                            restaurantStatuses = restaurantStatusMap,
                            busyOrderId = busyOrderId,
                            onAdvanceOrder = viewModel::restaurantAdvanceOrder,
                            onToggleRestaurantOpen = viewModel::toggleRestaurantOpen,
                            onLinkRestaurant = viewModel::claimRestaurantForPartner,
                            onSaveUpi = viewModel::saveRestaurantUpi,
                            onSaveBank = viewModel::saveRestaurantBank,
                            onRequestWithdrawal = viewModel::requestRestaurantWithdrawal
                        )
                        MainTab.RIDER -> RiderDeliveryScreen(
                            selectedZone = selectedZone,
                            riderOnline = riderOnline,
                            availableOrders = riderAvailable,
                            assignedOrders = riderAssigned,
                            payouts = riderPayouts,
                            savedUpiId = profile?.riderUpiId,
                            simulatingOrderId = simulatingOrderId,
                            busyOrderId = busyOrderId,
                            onToggleOnline = viewModel::setRiderOnline,
                            onClaimOrder = viewModel::claimDelivery,
                            onStartAllottedDelivery = viewModel::startAllottedDelivery,
                            onSaveUpi = viewModel::saveRiderUpi,
                            onRequestWithdrawal = viewModel::requestRiderWithdrawal,
                            onPushGpsPoint = viewModel::pushRiderGpsPoint,
                            onStartSimRoute = viewModel::startSimulatedRoute,
                            onStopSimRoute = viewModel::stopSimulatedRoute,
                            onMarkDelivered = viewModel::markDelivered
                        )
                        MainTab.ADMIN -> AdminOwnerScreen(
                            isOwnerAdmin = viewModel.isOwnerAdmin,
                            currentEmail = viewModel.userEmail,
                            allOrders = adminOrders,
                            allUsers = adminUsers,
                            allPayouts = adminPayouts,
                            allRestaurantPayouts = adminRestaurantPayouts,
                            restaurantStatuses = restaurantStatusMap,
                            busyOrderId = busyOrderId,
                            onAdminOverrideOrder = viewModel::adminOverrideOrder,
                            onAdminAllotOrder = viewModel::adminAllotOrder,
                            onAdminAssignRestaurantOwner = viewModel::adminAssignRestaurantOwner,
                            onSettlePayout = viewModel::adminSettlePayout,
                            onSettleRestaurantPayout = viewModel::adminSettleRestaurantPayout,
                            onToggleRestaurantOpen = viewModel::toggleRestaurantOpen
                        )
                    }
                }
            }
        }
    }

    if (showZonePicker) {
        ZonePickerBottomSheet(
            currentZone = selectedZone,
            onSelect = viewModel::selectZone,
            onDismiss = { showZonePicker = false }
        )
    }

    if (showAiAssistant) {
        AiAssistantBottomSheet(onDismiss = { showAiAssistant = false })
    }
}
