package com.example.data

import com.example.R

object CatalogData {

    val foodCategories = listOf("All", "Biryani", "Thali", "Momos & Rolls", "Sweets & Chai", "Pure Veg")

    val restaurants: List<Restaurant> = listOf(
        // --- KHOWAI (24.0666, 91.6064) ---
        Restaurant(
            id = "rest_khowai_royal",
            name = "Royal Handi Khowai",
            zone = ServiceZone.KHOWAI,
            cuisine = "Biryani • Mughlai • Kebabs",
            address = "Subhas Park Main Rd, Khowai",
            lat = 24.0684,
            lng = 91.6089,
            rating = 4.6,
            ratingCount = "420+",
            deliveryMins = 28,
            deliveryFeeInr = 25,
            pureVeg = false,
            offerText = "₹50 OFF above ₹299",
            upiId = "royalhandi.khowai@okaxis",
            heroImageRes = R.drawable.img_hero_biryani,
            menu = listOf(
                MenuItem(
                    id = "kh_r1",
                    name = "Chicken Dum Biryani",
                    description = "Slow-cooked basmati rice with saffron, boiled egg, mint & spicy raita.",
                    priceInr = 199,
                    vegetarian = false,
                    bestseller = true,
                    category = "Biryani",
                    imageRes = R.drawable.img_hero_biryani
                ),
                MenuItem(
                    id = "kh_r2",
                    name = "Mutton Royal Handi Biryani",
                    description = "Tender slow-braised mutton layered with aromatic ghee rice.",
                    priceInr = 289,
                    vegetarian = false,
                    bestseller = true,
                    category = "Biryani",
                    imageRes = R.drawable.img_hero_biryani
                ),
                MenuItem(
                    id = "kh_r3",
                    name = "Paneer Tikka Roll",
                    description = "Char-grilled smoky paneer wrapped in flaky laccha paratha.",
                    priceInr = 119,
                    vegetarian = true,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                ),
                MenuItem(
                    id = "kh_r4",
                    name = "Gulab Jamun (4 Pcs)",
                    description = "Warm cardamom-saffron syrupy khoya dumplings with pistachio.",
                    priceInr = 89,
                    vegetarian = true,
                    category = "Sweets & Chai",
                    imageRes = R.drawable.img_dessert_chai
                )
            )
        ),
        Restaurant(
            id = "rest_khowai_gomati",
            name = "Tripura Annapurna Thali",
            zone = ServiceZone.KHOWAI,
            cuisine = "Bengali • Local Thali • Fish",
            address = "Hospital Chowmuhani, Khowai",
            lat = 24.0639,
            lng = 91.6038,
            rating = 4.5,
            ratingCount = "310+",
            deliveryMins = 24,
            deliveryFeeInr = 20,
            pureVeg = false,
            offerText = "Free delivery above ₹249",
            upiId = "annapurna.khowai@ybl",
            heroImageRes = R.drawable.img_thali_meal,
            menu = listOf(
                MenuItem(
                    id = "kh_g1",
                    name = "Classic Rohu Fish Thali",
                    description = "Steamed rice, golden rohu curry, moong dal, crispy bhaja & chutney.",
                    priceInr = 165,
                    vegetarian = false,
                    bestseller = true,
                    category = "Thali",
                    imageRes = R.drawable.img_thali_meal
                ),
                MenuItem(
                    id = "kh_g2",
                    name = "Pure Veg Homestyle Thali",
                    description = "Rice, dal fry, seasonal sabzi, paneer masala, papad & tangy chutney.",
                    priceInr = 135,
                    vegetarian = true,
                    bestseller = true,
                    category = "Pure Veg",
                    imageRes = R.drawable.img_thali_meal
                ),
                MenuItem(
                    id = "kh_g3",
                    name = "Kulhad Masala Chai (2 Cups)",
                    description = "Freshly crushed ginger, cardamom & cinnamon clay-cup tea.",
                    priceInr = 60,
                    vegetarian = true,
                    category = "Sweets & Chai",
                    imageRes = R.drawable.img_dessert_chai
                )
            )
        ),
        Restaurant(
            id = "rest_khowai_momo",
            name = "Hilltop Momos & Rolls",
            zone = ServiceZone.KHOWAI,
            cuisine = "Momos • Kathi Rolls • Fast Food",
            address = "Office Tilla Road, Khowai",
            lat = 24.0672,
            lng = 91.6041,
            rating = 4.7,
            ratingCount = "540+",
            deliveryMins = 20,
            deliveryFeeInr = 15,
            pureVeg = false,
            offerText = "Flat ₹30 OFF on combos",
            upiId = "hilltopmomo.khowai@okicici",
            heroImageRes = R.drawable.img_momos_roll,
            menu = listOf(
                MenuItem(
                    id = "kh_m1",
                    name = "Pan-Tossed Chicken Momos (8 Pcs)",
                    description = "Crispy sesame-tossed dumplings served with fiery red garlic chutney.",
                    priceInr = 129,
                    vegetarian = false,
                    bestseller = true,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                ),
                MenuItem(
                    id = "kh_m2",
                    name = "Double Egg Chicken Roll",
                    description = "Street-style Kolkata kathi roll loaded with spiced tikka & onions.",
                    priceInr = 110,
                    vegetarian = false,
                    bestseller = true,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                ),
                MenuItem(
                    id = "kh_m3",
                    name = "Steamed Veg Momos (8 Pcs)",
                    description = "Soft dumplings stuffed with spiced cabbage, carrot & herbs.",
                    priceInr = 89,
                    vegetarian = true,
                    category = "Pure Veg",
                    imageRes = R.drawable.img_momos_roll
                )
            )
        ),

        // --- KALYANPUR (23.9522, 91.6164) ---
        Restaurant(
            id = "rest_kalyanpur_bazar",
            name = "Kalyanpur Spice Kitchen",
            zone = ServiceZone.KALYANPUR,
            cuisine = "Thali • Biryani • Indian",
            address = "Kalyanpur Bazar Chowmuhani",
            lat = 23.9541,
            lng = 91.6188,
            rating = 4.5,
            ratingCount = "190+",
            deliveryMins = 25,
            deliveryFeeInr = 20,
            pureVeg = false,
            offerText = "₹40 OFF on first order",
            upiId = "kalyanpurspice@okhdfcbank",
            heroImageRes = R.drawable.img_thali_meal,
            menu = listOf(
                MenuItem(
                    id = "kl_b1",
                    name = "Special Katla Fish Thali",
                    description = "Aromatic rice, mustard katla curry, dal, begun bhaja & lemon.",
                    priceInr = 179,
                    vegetarian = false,
                    bestseller = true,
                    category = "Thali",
                    imageRes = R.drawable.img_thali_meal
                ),
                MenuItem(
                    id = "kl_b2",
                    name = "Hyderabadi Egg Biryani",
                    description = "Fragrant spiced biryani with two roasted eggs & raita.",
                    priceInr = 149,
                    vegetarian = false,
                    category = "Biryani",
                    imageRes = R.drawable.img_hero_biryani
                ),
                MenuItem(
                    id = "kl_b3",
                    name = "Veg Deluxe Thali",
                    description = "Paneer butter masala, jeera dal, rice, bhaja & gulab jamun.",
                    priceInr = 145,
                    vegetarian = true,
                    category = "Pure Veg",
                    imageRes = R.drawable.img_thali_meal
                )
            )
        ),
        Restaurant(
            id = "rest_kalyanpur_corner",
            name = "Kamalnagar Chai & Snacks",
            zone = ServiceZone.KALYANPUR,
            cuisine = "Momos • Sweets • Kulhad Chai",
            address = "Kamalnagar Road, Kalyanpur",
            lat = 23.9502,
            lng = 91.6143,
            rating = 4.6,
            ratingCount = "220+",
            deliveryMins = 18,
            deliveryFeeInr = 15,
            pureVeg = true,
            offerText = "Free Chai above ₹199",
            upiId = "kamalnagar.chai@ybl",
            heroImageRes = R.drawable.img_dessert_chai,
            menu = listOf(
                MenuItem(
                    id = "kl_c1",
                    name = "Gulab Jamun & Kulhad Chai Combo",
                    description = "Two warm gulab jamun with frothy saffron masala chai.",
                    priceInr = 95,
                    vegetarian = true,
                    bestseller = true,
                    category = "Sweets & Chai",
                    imageRes = R.drawable.img_dessert_chai
                ),
                MenuItem(
                    id = "kl_c2",
                    name = "Cheese Corn Momos (6 Pcs)",
                    description = "Creamy cheese and sweet corn dumplings with spicy dip.",
                    priceInr = 109,
                    vegetarian = true,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                )
            )
        ),

        // --- TELIAMURA (23.8442, 91.6356) ---
        Restaurant(
            id = "rest_teliamura_highway",
            name = "NH-08 Biryani & Tandoor",
            zone = ServiceZone.TELIAMURA,
            cuisine = "Biryani • Rolls • North Indian",
            address = "Assam-Agartala Rd, Teliamura",
            lat = 23.8468,
            lng = 91.6382,
            rating = 4.7,
            ratingCount = "610+",
            deliveryMins = 26,
            deliveryFeeInr = 20,
            pureVeg = false,
            offerText = "₹50 OFF with code KHOWAI50",
            upiId = "nh08biryani.tlm@okaxis",
            heroImageRes = R.drawable.img_hero_biryani,
            menu = listOf(
                MenuItem(
                    id = "tl_h1",
                    name = "Teliamura Special Chicken Biryani",
                    description = "Large handi portion with tender chicken leg, egg & mint raita.",
                    priceInr = 215,
                    vegetarian = false,
                    bestseller = true,
                    category = "Biryani",
                    imageRes = R.drawable.img_hero_biryani
                ),
                MenuItem(
                    id = "tl_h2",
                    name = "Spicy Chicken Kathi Roll",
                    description = "Smoky roasted chicken wrapped in crispy paratha with green chili.",
                    priceInr = 115,
                    vegetarian = false,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                ),
                MenuItem(
                    id = "tl_h3",
                    name = "Paneer Dum Biryani",
                    description = "Marinated malai paneer layered with golden saffron basmati.",
                    priceInr = 175,
                    vegetarian = true,
                    category = "Pure Veg",
                    imageRes = R.drawable.img_hero_biryani
                )
            )
        ),
        Restaurant(
            id = "rest_teliamura_karailong",
            name = "Karailong Rasoi",
            zone = ServiceZone.TELIAMURA,
            cuisine = "Tripura Thali • Sweets • Chai",
            address = "Station Road, Karailong, Teliamura",
            lat = 23.8419,
            lng = 91.6327,
            rating = 4.6,
            ratingCount = "280+",
            deliveryMins = 22,
            deliveryFeeInr = 20,
            pureVeg = false,
            offerText = "10% OFF on thali orders",
            upiId = "karailongrasoi@okicici",
            heroImageRes = R.drawable.img_thali_meal,
            menu = listOf(
                MenuItem(
                    id = "tl_k1",
                    name = "Heritage Fish & Dal Thali",
                    description = "Steamed rice, spiced fish curry, lentil dal, crispy fritters & chutney.",
                    priceInr = 170,
                    vegetarian = false,
                    bestseller = true,
                    category = "Thali",
                    imageRes = R.drawable.img_thali_meal
                ),
                MenuItem(
                    id = "tl_k2",
                    name = "Crispy Fried Momos (8 Pcs)",
                    description = "Golden crunchy chicken momos tossed with chili sesame glaze.",
                    priceInr = 125,
                    vegetarian = false,
                    category = "Momos & Rolls",
                    imageRes = R.drawable.img_momos_roll
                ),
                MenuItem(
                    id = "tl_k3",
                    name = "Hot Gulab Jamun Platter",
                    description = "Four soft gulab jamun drizzled with saffron rose syrup & chai.",
                    priceInr = 110,
                    vegetarian = true,
                    category = "Sweets & Chai",
                    imageRes = R.drawable.img_dessert_chai
                )
            )
        )
    )

    fun restaurantsForZone(zone: ServiceZone): List<Restaurant> =
        restaurants.filter { it.zone == zone }

    fun findById(id: String?): Restaurant? =
        restaurants.firstOrNull { it.id == id }
}
