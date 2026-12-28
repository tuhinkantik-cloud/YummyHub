const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CUSTOMER_UID = "customer_123";
const OWNER_UID = "owner_456";
const RIDER_UID = "rider_789";
const STRANGER_UID = "stranger_999";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validOrderPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    customerId: CUSTOMER_UID,
    customerName: "Tuhin Das",
    customerPhone: "9862012345",
    deliveryAddress: "Office Tilla, Near Subhas Park, Khowai",
    customerLat: 24.0652,
    customerLng: 91.6054,
    zone: "Khowai",
    restaurantId: "rest_khowai_royal",
    restaurantName: "Royal Handi Khowai",
    restaurantOwnerId: OWNER_UID,
    restaurantLat: 24.0681,
    restaurantLng: 91.6092,
    itemsSummary: "1x Chicken Dum Biryani, 1x Kulhad Masala Chai",
    itemCount: 2,
    subtotalInr: 260,
    deliveryFeeInr: 25,
    discountInr: 0,
    totalInr: 285,
    paymentMethod: "UPI",
    paymentStatus: "PAID",
    paymentRef: "UPI-KHW-884210",
    status: "PLACED",
    estimatedMinutes: 30,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("orders").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("orders").doc("ord_1").set(validOrderPayload()));
});

test("UserProfile enforces owner isolation and schema validation", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Tuhin Das",
      email: "tuhin@example.com",
      selectedZone: "Khowai",
      activeRole: "CUSTOMER",
      riderOnline: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & update denied
  await assertFails(strangerDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(
    strangerDb.collection("users").doc(CUSTOMER_UID).update({
      selectedZone: "Teliamura",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid zone rejected
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      selectedZone: "Mumbai",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      selectedZone: "Kalyanpur",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      selectedZone: "Teliamura",
      activeRole: "RIDER",
      riderOnline: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Order full lifecycle: place, restaurant accept/prepare/ready, rider claim, live GPS, deliver", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  // Customer creates order (no @DocumentId `id` field)
  await assertSucceeds(
    customerDb.collection("orders").doc("ord_life_1").set(validOrderPayload())
  );

  // Stranger cannot read PLACED order
  await assertFails(strangerDb.collection("orders").doc("ord_life_1").get());

  // Unfiltered list fails
  await assertFails(strangerDb.collection("orders").get());

  // Scoped customer & restaurant queries succeed
  await assertSucceeds(
    customerDb.collection("orders").where("customerId", "==", CUSTOMER_UID).get()
  );
  await assertSucceeds(
    ownerDb.collection("orders").where("restaurantOwnerId", "==", OWNER_UID).get()
  );

  // Customer cannot self-accept order
  await assertFails(
    customerDb.collection("orders").doc("ord_life_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Restaurant cannot skip from PLACED directly to READY_FOR_PICKUP
  await assertFails(
    ownerDb.collection("orders").doc("ord_life_1").update({
      status: "READY_FOR_PICKUP",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Restaurant accepts -> prepares -> marks ready
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_life_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_life_1").update({
      status: "PREPARING",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_life_1").update({
      status: "READY_FOR_PICKUP",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Rider can list READY_FOR_PICKUP orders in Khowai zone
  await assertSucceeds(
    riderDb
      .collection("orders")
      .where("status", "==", "READY_FOR_PICKUP")
      .where("zone", "==", "Khowai")
      .get()
  );

  // Rider claims delivery
  await assertSucceeds(
    riderDb.collection("orders").doc("ord_life_1").update({
      riderId: RIDER_UID,
      riderName: "Bikash Debbarma",
      status: "OUT_FOR_DELIVERY",
      riderLat: 24.0679,
      riderLng: 91.6088,
      riderHeading: 210,
      riderUpdatedAt: new Date(Date.now() - 700),
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Stranger cannot hijack live GPS updates
  await assertFails(
    strangerDb.collection("orders").doc("ord_life_1").update({
      riderLat: 24.0,
      riderLng: 91.5,
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Assigned rider pushes live GPS update
  await assertSucceeds(
    riderDb.collection("orders").doc("ord_life_1").update({
      riderLat: 24.0665,
      riderLng: 91.6071,
      riderHeading: 225,
      riderUpdatedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Assigned rider marks order DELIVERED
  await assertSucceeds(
    riderDb.collection("orders").doc("ord_life_1").update({
      status: "DELIVERED",
      riderLat: 24.0652,
      riderLng: 91.6054,
      riderUpdatedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Terminal state lock: cannot mutate DELIVERED order
  await assertFails(
    ownerDb.collection("orders").doc("ord_life_1").update({
      status: "REJECTED",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    riderDb.collection("orders").doc("ord_life_1").update({
      riderLat: 24.06,
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Restaurant reject refunds PAID order and rejects ghost fields / id field", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // Reject extra `id` field matching @DocumentId trap
  await assertFails(
    customerDb.collection("orders").doc("ord_bad_id").set(validOrderPayload({ id: "ord_bad_id" }))
  );

  // Reject shadow/ghost field
  await assertFails(
    customerDb.collection("orders").doc("ord_ghost").set(validOrderPayload({ isAdmin: true }))
  );

  // Place valid PAID order & reject with refund
  await assertSucceeds(
    customerDb.collection("orders").doc("ord_rej_1").set(validOrderPayload())
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_rej_1").update({
      status: "REJECTED",
      paymentStatus: "REFUNDED",
      rejectionReason: "Item out of stock",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Locked after rejection
  await assertFails(
    ownerDb.collection("orders").doc("ord_rej_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("RestaurantStatus CRUD enforces owner isolation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  await assertSucceeds(
    ownerDb.collection("restaurant_status").doc("rest_khowai_royal").set({
      ownerId: OWNER_UID,
      restaurantId: "rest_khowai_royal",
      zone: "Khowai",
      acceptingOrders: true,
      prepTimeMinutes: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    strangerDb.collection("restaurant_status").doc("rest_khowai_royal").update({
      acceptingOrders: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    strangerDb.collection("restaurant_status").doc("rest_khowai_royal").get()
  );
});

test("Admin RBAC: verified owner monitors & overrides; unverified spoofed email denied", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "Tuhinkantik@gmail.com",
      email_verified: false,
    })
    .firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext("admin_uid", {
      email: "Tuhinkantik@gmail.com",
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(
    customerDb.collection("orders").doc("ord_admin_1").set(validOrderPayload())
  );

  // Spoofed unverified email MUST be denied
  await assertFails(spoofedAdminDb.collection("orders").get());
  await assertFails(spoofedAdminDb.collection("orders").doc("ord_admin_1").get());
  await assertFails(
    spoofedAdminDb.collection("orders").doc("ord_admin_1").update({
      status: "REJECTED",
      paymentStatus: "REFUNDED",
      rejectionReason: "Spoof",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Non-admin cannot self-assign ADMIN role in their profile
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Attacker",
      selectedZone: "Khowai",
      activeRole: "ADMIN",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified owner Admin can list all orders and override stuck order
  await assertSucceeds(verifiedAdminDb.collection("orders").get());
  await assertSucceeds(
    verifiedAdminDb.collection("orders").doc("ord_admin_1").update({
      status: "ACCEPTED",
      estimatedMinutes: 35,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(verifiedAdminDb.collection("users").get());
});

test("Allotment flow: Admin assigns restaurant & rider, pre-allotted rider picks up, non-admin denied reassignment", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext("admin_uid", {
      email: "Tuhinkantik@gmail.com",
      email_verified: true,
    })
    .firestore();

  // Customer places order with unassigned placeholder owner
  await assertSucceeds(
    customerDb.collection("orders").doc("ord_allot_1").set(
      validOrderPayload({ restaurantOwnerId: "unassigned_rest_khowai_royal" })
    )
  );

  // Non-admin cannot reassign restaurantOwnerId
  await assertFails(
    strangerDb.collection("orders").doc("ord_allot_1").update({
      restaurantOwnerId: STRANGER_UID,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Admin allots order to registered Restaurant Partner & Rider
  await assertSucceeds(
    verifiedAdminDb.collection("orders").doc("ord_allot_1").update({
      restaurantOwnerId: OWNER_UID,
      riderId: RIDER_UID,
      riderName: "Bikash Debbarma",
      updatedAt: new Date(Date.now() - 750),
    })
  );

  // Pre-allotted Rider can read & list their allotted order while still PLACED
  await assertSucceeds(
    riderDb.collection("orders").where("riderId", "==", RIDER_UID).get()
  );

  // Allotted Rider cannot start pickup before kitchen marks READY_FOR_PICKUP
  await assertFails(
    riderDb.collection("orders").doc("ord_allot_1").update({
      status: "OUT_FOR_DELIVERY",
      riderLat: 24.0681,
      riderLng: 91.6092,
      riderHeading: 0,
      riderUpdatedAt: new Date(Date.now() - 700),
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Allotted Restaurant Partner moves order PLACED -> ACCEPTED -> PREPARING -> READY_FOR_PICKUP
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_allot_1").update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 650),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_allot_1").update({
      status: "PREPARING",
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("ord_allot_1").update({
      status: "READY_FOR_PICKUP",
      updatedAt: new Date(Date.now() - 550),
    })
  );

  // Pre-allotted Rider starts delivery from READY_FOR_PICKUP -> OUT_FOR_DELIVERY
  await assertSucceeds(
    riderDb.collection("orders").doc("ord_allot_1").update({
      status: "OUT_FOR_DELIVERY",
      riderLat: 24.0681,
      riderLng: 91.6092,
      riderHeading: 180,
      riderUpdatedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Pre-allotted Rider marks DELIVERED
  await assertSucceeds(
    riderDb.collection("orders").doc("ord_allot_1").update({
      status: "DELIVERED",
      paymentStatus: "PAID",
      riderLat: 24.0652,
      riderLng: 91.6054,
      riderUpdatedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // RestaurantStatus: Admin can assign/reassign ownerId; stranger cannot
  await assertSucceeds(
    ownerDb.collection("restaurant_status").doc("rest_khowai_royal").set({
      ownerId: OWNER_UID,
      restaurantId: "rest_khowai_royal",
      zone: "Khowai",
      acceptingOrders: true,
      prepTimeMinutes: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    strangerDb.collection("restaurant_status").doc("rest_khowai_royal").update({
      ownerId: STRANGER_UID,
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    verifiedAdminDb.collection("restaurant_status").doc("rest_khowai_royal").update({
      ownerId: STRANGER_UID,
      updatedAt: new Date(Date.now() - 800),
    })
  );
});

test("Auto-allotment on order create routes to online rider and blocks offline/unregistered riderId", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  // Stranger cannot spoof rider's online presence
  await assertFails(
    strangerDb.collection("online_riders").doc(RIDER_UID).set({
      riderId: RIDER_UID,
      displayName: "Spoof",
      zone: "Khowai",
      online: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Rider marks themselves online (non-PII presence)
  await assertSucceeds(
    riderDb.collection("online_riders").doc(RIDER_UID).set({
      riderId: RIDER_UID,
      displayName: "Bikash Debbarma",
      zone: "Khowai",
      online: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer can query online riders in Khowai
  await assertSucceeds(
    customerDb.collection("online_riders")
      .where("zone", "==", "Khowai")
      .where("online", "==", true)
      .get()
  );

  // Cannot auto-assign a riderId who is not online
  await assertFails(
    customerDb.collection("orders").doc("ord_bad_rider").set(
      validOrderPayload({ riderId: STRANGER_UID, riderName: "Ghost" })
    )
  );

  // Can auto-assign online rider right at order creation time
  await assertSucceeds(
    customerDb.collection("orders").doc("ord_auto_1").set(
      validOrderPayload({ riderId: RIDER_UID, riderName: "Bikash Debbarma" })
    )
  );

  // Online rider immediately sees the auto-allotted PLACED order
  await assertSucceeds(
    riderDb.collection("orders").where("riderId", "==", RIDER_UID).get()
  );

  // Once rider goes offline, new orders cannot auto-assign them
  await assertSucceeds(
    riderDb.collection("online_riders").doc(RIDER_UID).update({
      online: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    customerDb.collection("orders").doc("ord_offline_rider").set(
      validOrderPayload({ riderId: RIDER_UID, riderName: "Bikash Debbarma" })
    )
  );
});

test("Rider Wallet payouts enforce 2% admin commission, owner isolation, and admin-only settlement", async () => {
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext("admin_uid", {
      email: "Tuhinkantik@gmail.com",
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // Tampered commission (0% instead of 2%) must fail
  await assertFails(
    riderDb.collection("rider_payouts").doc("pay_bad_comm").set({
      riderId: RIDER_UID,
      riderName: "Bikash Debbarma",
      upiId: "bikash@okaxis",
      grossAmountPaise: 10000,
      commissionPaise: 0,
      netAmountPaise: 10000,
      deliveredOrdersCount: 3,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rider cannot self-mark payout PAID
  await assertFails(
    riderDb.collection("rider_payouts").doc("pay_self_paid").set({
      riderId: RIDER_UID,
      riderName: "Bikash Debbarma",
      upiId: "bikash@okaxis",
      grossAmountPaise: 10000,
      commissionPaise: 200,
      netAmountPaise: 9800,
      deliveredOrdersCount: 3,
      status: "PAID",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid payout request with exact 2% commission (₹100 gross -> ₹2 admin commission -> ₹98 net)
  await assertSucceeds(
    riderDb.collection("rider_payouts").doc("pay_ok_1").set({
      riderId: RIDER_UID,
      riderName: "Bikash Debbarma",
      upiId: "bikash@okaxis",
      grossAmountPaise: 10000,
      commissionPaise: 200,
      netAmountPaise: 9800,
      deliveredOrdersCount: 3,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Stranger cannot read or settle rider's payout
  await assertFails(strangerDb.collection("rider_payouts").doc("pay_ok_1").get());
  await assertFails(
    strangerDb.collection("rider_payouts").doc("pay_ok_1").update({
      status: "PAID",
      utrRef: "FAKE",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Admin can list all payouts and mark PAID with UTR reference
  await assertSucceeds(verifiedAdminDb.collection("rider_payouts").get());
  await assertSucceeds(
    verifiedAdminDb.collection("rider_payouts").doc("pay_ok_1").update({
      status: "PAID",
      utrRef: "UTR4299100284",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Restaurant Wallet payouts support UPI and Bank, enforce 2% admin commission, and restrict settlement to Admin", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext("admin_uid", {
      email: "Tuhinkantik@gmail.com",
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // Tampered 1% commission must fail
  await assertFails(
    ownerDb.collection("restaurant_payouts").doc("rpay_bad_comm").set({
      ownerId: OWNER_UID,
      ownerName: "Royal Handi Owner",
      restaurantId: "rest_khowai_royal",
      restaurantName: "Royal Handi Khowai",
      payoutMethod: "UPI",
      destination: "royalhandi@okaxis",
      upiId: "royalhandi@okaxis",
      grossAmountPaise: 50000,
      commissionPaise: 500,
      netAmountPaise: 49500,
      deliveredOrdersCount: 4,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid Bank withdrawal request (₹500 gross -> ₹10 admin 2% -> ₹490 net)
  await assertSucceeds(
    ownerDb.collection("restaurant_payouts").doc("rpay_bank_1").set({
      ownerId: OWNER_UID,
      ownerName: "Royal Handi Owner",
      restaurantId: "rest_khowai_royal",
      restaurantName: "Royal Handi Khowai",
      payoutMethod: "BANK",
      destination: "Royal Handi • A/C 38291044551 • SBIN0001234",
      bankAccount: "38291044551",
      bankIfsc: "SBIN0001234",
      accountHolder: "Royal Handi",
      grossAmountPaise: 50000,
      commissionPaise: 1000,
      netAmountPaise: 49000,
      deliveredOrdersCount: 4,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can list their own payouts; stranger cannot read or settle
  await assertSucceeds(
    ownerDb.collection("restaurant_payouts").where("ownerId", "==", OWNER_UID).get()
  );
  await assertFails(strangerDb.collection("restaurant_payouts").doc("rpay_bank_1").get());
  await assertFails(
    ownerDb.collection("restaurant_payouts").doc("rpay_bank_1").update({
      status: "PAID",
      utrRef: "SELF",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Admin can list all restaurant payouts and mark PAID with UTR reference
  await assertSucceeds(verifiedAdminDb.collection("restaurant_payouts").get());
  await assertSucceeds(
    verifiedAdminDb.collection("restaurant_payouts").doc("rpay_bank_1").update({
      status: "PAID",
      utrRef: "IMPS992817263",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});





