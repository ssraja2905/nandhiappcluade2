const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_customer_123";
const BOB_UID = "bob_customer_456";
const OWNER_UID = "partner_owner_ws1";
const TECH_UID = "tech_emp_ws1";
const ACCOUNTANT_UID = "acc_emp_ws1";
const OTHER_WORKSHOP_STAFF_UID = "partner_owner_ws2";
const SUPER_ADMIN_UID = "super_admin_raja";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

async function seedWorkshopAndStaff() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workshops").doc("ws_1").set({
      id: "ws_1",
      name: "Nandhi Auto Care",
      ownerUserId: OWNER_UID,
      isOpen: true,
      approvalStatus: "APPROVED",
      availableTimeSlots: ["09:30 AM - 10:30 AM", "11:30 AM - 12:30 PM"],
      disabledTimeSlots: [],
    });
    await db.collection("workshops").doc("ws_2").set({
      id: "ws_2",
      name: "Other Garage",
      ownerUserId: OTHER_WORKSHOP_STAFF_UID,
      isOpen: true,
      approvalStatus: "APPROVED",
    });
    await db.collection("users").doc(OWNER_UID).set({
      id: OWNER_UID,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_1",
    });
    await db.collection("users").doc(OTHER_WORKSHOP_STAFF_UID).set({
      id: OTHER_WORKSHOP_STAFF_UID,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_2",
    });
    await db.collection("workshopEmployees").doc(TECH_UID).set({
      id: TECH_UID,
      workshopId: "ws_1",
      name: "Karthik Tech",
      role: "TECHNICIAN",
      isActive: true,
    });
    await db.collection("workshopEmployees").doc(ACCOUNTANT_UID).set({
      id: ACCOUNTANT_UID,
      workshopId: "ws_1",
      name: "Priya Accounts",
      role: "ACCOUNTANT",
      isActive: true,
    });
  });
}

// =========================================================================
// 1. UNAUTHENTICATED ACCESS DENIALS & PUBLIC READS
// =========================================================================

test("Unauthenticated: denied reading private collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("vehicles").get());
  await assertFails(unauthDb.collection("bookings").get());
  await assertFails(unauthDb.collection("workshopCustomers").get());
  await assertFails(unauthDb.collection("jobCards").get());
  await assertFails(unauthDb.collection("inventoryItems").get());
  await assertFails(unauthDb.collection("workshopExpenses").get());
  await assertFails(unauthDb.collection("workshopEmployees").get());
  await assertFails(unauthDb.collection("dailyAttendance").get());
  await assertFails(unauthDb.collection("leaveApplications").get());
  await assertFails(unauthDb.collection("auditEvents").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Public read allowed on workshops, workshop services, and reviews; unauth write denied", async () => {
  await seedWorkshopAndStaff();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("workshops").doc("ws_1").get());
  await assertSucceeds(unauthDb.collection("workshops").doc("ws_1").collection("services").get());
  await assertSucceeds(unauthDb.collection("reviews").get());
  await assertFails(unauthDb.collection("workshops").doc("ws_hacked").set({ name: "Hack" }));
});

// =========================================================================
// 2. USERS PROFILE & ZERO-TRUST PRIVILEGE ESCALATION BLOCK
// =========================================================================

test("Customer user creation works for CUSTOMER role and blocks ADMIN escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      name: "Alice",
      email: "alice@example.com",
      phone: "9876543210",
      role: "CUSTOMER",
    })
  );

  // Escalation to ADMIN or setting arbitrary workshopId must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ role: "ADMIN" })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({ role: "WORKSHOP_PARTNER", workshopId: "ws_1" })
  );
});

// =========================================================================
// 3. CUSTOMER GARAGE VEHICLES (CAR / BIKE / SUV) STRICT ISOLATION
// =========================================================================

test("Customer Garage: owner can CRUD Car, Bike, SUV; other customer denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const car = {
    id: "v_car_1",
    userId: ALICE_UID,
    customerId: ALICE_UID,
    make: "Hyundai",
    model: "Creta",
    type: "SUV",
    regNumber: "TN 38 AA 1111",
  };
  await assertSucceeds(aliceDb.collection("vehicles").doc("v_car_1").set(car));
  await assertSucceeds(aliceDb.collection("vehicles").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("vehicles").doc("v_car_1").update({ odometerKm: 28000 }));

  // Cross-user isolation
  await assertFails(bobDb.collection("vehicles").doc("v_car_1").get());
  await assertFails(bobDb.collection("vehicles").doc("v_car_1").update({ make: "Hacked" }));
  await assertFails(bobDb.collection("vehicles").doc("v_car_1").delete());
  await assertFails(bobDb.collection("vehicles").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("vehicles").get());

  // Cannot forge vehicle belonging to Alice
  await assertFails(
    bobDb.collection("vehicles").doc("v_forged").set({
      id: "v_forged",
      userId: ALICE_UID,
      make: "Royal Enfield",
      model: "Classic 350",
      type: "BIKE",
    })
  );

  await assertSucceeds(aliceDb.collection("vehicles").doc("v_car_1").delete());
});

// =========================================================================
// 4. BOOKINGS & PAYMENT TAMPER PROTECTION
// =========================================================================

test("Bookings: customer CRUD own bookings, cross-customer blocked, isPaid tamper blocked, workshop staff allowed", async () => {
  await seedWorkshopAndStaff();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("bookings").doc("bk_1").set({
      id: "bk_1",
      customerId: ALICE_UID,
      workshopId: "ws_1",
      status: "REQUESTED",
      isPaid: false,
      totalAmount: 2499,
      scheduledTimeSlot: "09:30 AM - 10:30 AM",
    })
  );

  // Alice can edit notes/slot
  await assertSucceeds(aliceDb.collection("bookings").doc("bk_1").update({ scheduledTimeSlot: "11:30 AM - 12:30 PM" }));

  // Alice cannot self-mark booking as paid
  await assertFails(aliceDb.collection("bookings").doc("bk_1").update({ isPaid: true }));

  // Bob cannot read or mutate Alice's booking
  await assertFails(bobDb.collection("bookings").doc("bk_1").get());
  await assertFails(bobDb.collection("bookings").doc("bk_1").update({ status: "CANCELLED" }));

  // Workshop ws_1 owner CAN view and advance status
  await assertSucceeds(ownerDb.collection("bookings").where("workshopId", "==", "ws_1").get());
  await assertSucceeds(ownerDb.collection("bookings").doc("bk_1").update({ status: "ACCEPTED" }));

  // Other workshop ws_2 CANNOT read ws_1 booking
  const otherWsDb = testEnv.authenticatedContext(OTHER_WORKSHOP_STAFF_UID).firestore();
  await assertFails(otherWsDb.collection("bookings").doc("bk_1").get());
});

// =========================================================================
// 5. WORKSHOP CRM / ERP / HRMS & TIME SLOTS REALTIME ACCESS CONTROL
// =========================================================================

test("Workshop Time Slots: owner can toggle disabledTimeSlots, customer cannot", async () => {
  await seedWorkshopAndStaff();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  await assertFails(
    aliceDb.collection("workshops").doc("ws_1").update({
      disabledTimeSlots: ["09:30 AM - 10:30 AM"],
    })
  );
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_1").update({
      disabledTimeSlots: ["09:30 AM - 10:30 AM"],
      isOpen: false,
    })
  );
});

test("Workshop CRM (customers, leads, inquiries, feedbacks): scoped to ws_1 staff", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const otherWsDb = testEnv.authenticatedContext(OTHER_WORKSHOP_STAFF_UID).firestore();

  await assertSucceeds(
    ownerDb.collection("workshopCustomers").doc("cust_1").set({
      id: "cust_1",
      workshopId: "ws_1",
      name: "Ravi Kumar",
      phone: "9999900001",
    })
  );
  await assertSucceeds(ownerDb.collection("workshopCustomers").where("workshopId", "==", "ws_1").get());
  await assertSucceeds(ownerDb.collection("workshopCustomers").doc("cust_1").update({ loyaltyTier: "GOLD" }));
  await assertSucceeds(
    ownerDb.collection("serviceReminderLeads").doc("rem_1").set({ id: "rem_1", workshopId: "ws_1", status: "DUE" })
  );
  await assertSucceeds(
    ownerDb.collection("customerInquiries").doc("inq_1").set({ id: "inq_1", workshopId: "ws_1", stage: "NEW_INQUIRY" })
  );
  await assertSucceeds(
    aliceDb.collection("customerFeedbacks").doc("fb_1").set({
      id: "fb_1",
      workshopId: "ws_1",
      customerId: ALICE_UID,
      rating: 5,
    })
  );
  await assertSucceeds(ownerDb.collection("customerFeedbacks").where("workshopId", "==", "ws_1").get());

  // Cross-workshop and customer denials
  await assertFails(otherWsDb.collection("workshopCustomers").doc("cust_1").get());
  await assertFails(aliceDb.collection("workshopCustomers").doc("cust_1").get());
  await assertSucceeds(ownerDb.collection("workshopCustomers").doc("cust_1").delete());
});

test("Workshop ERP (bays, inventory, jobCards, suppliers, POs, expenses) & immutable stockMovements/auditEvents", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const accDb = testEnv.authenticatedContext(ACCOUNTANT_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const otherWsDb = testEnv.authenticatedContext(OTHER_WORKSHOP_STAFF_UID).firestore();

  await assertSucceeds(ownerDb.collection("workshopBays").doc("bay_1").set({ id: "bay_1", workshopId: "ws_1", bayNumber: 1 }));
  await assertSucceeds(ownerDb.collection("inventoryItems").doc("part_1").set({ id: "part_1", workshopId: "ws_1", name: "Oil Filter" }));
  await assertSucceeds(ownerDb.collection("suppliers").doc("sup_1").set({ id: "sup_1", workshopId: "ws_1", name: "Bosch India" }));
  await assertSucceeds(ownerDb.collection("purchaseOrders").doc("po_1").set({ id: "po_1", workshopId: "ws_1", poNumber: "PO-1" }));
  await assertSucceeds(ownerDb.collection("goodsReceipts").doc("grn_1").set({ id: "grn_1", workshopId: "ws_1", grnNumber: "GRN-1" }));
  await assertSucceeds(ownerDb.collection("supplierPayments").doc("sp_1").set({ id: "sp_1", workshopId: "ws_1", amount: 5000 }));
  await assertSucceeds(ownerDb.collection("workshopExpenses").doc("exp_1").set({ id: "exp_1", workshopId: "ws_1", amount: 1200 }));
  await assertSucceeds(ownerDb.collection("estimates").doc("est_1").set({ id: "est_1", workshopId: "ws_1", jobCardId: "jc_1" }));
  await assertSucceeds(ownerDb.collection("invoices").doc("INV-1").set({ invoiceNumber: "INV-1", workshopId: "ws_1", customerId: ALICE_UID }));
  await assertSucceeds(ownerDb.collection("payments").doc("pay_1").set({ id: "pay_1", workshopId: "ws_1", customerId: ALICE_UID, amount: 1500 }));
  await assertSucceeds(
    ownerDb.collection("jobCards").doc("jc_1").set({
      id: "jc_1",
      workshopId: "ws_1",
      technicianId: TECH_UID,
      customerId: ALICE_UID,
      stage: "IN_PROGRESS",
    })
  );

  // Technician sees assigned jobCard, accountant reads expenses
  await assertSucceeds(techDb.collection("jobCards").doc("jc_1").get());
  await assertSucceeds(accDb.collection("workshopExpenses").doc("exp_1").get());
  await assertFails(techDb.collection("workshopExpenses").doc("exp_1").get());

  // Append-only stockMovements & auditEvents cannot be updated or deleted
  await assertSucceeds(ownerDb.collection("stockMovements").doc("sm_1").set({ id: "sm_1", workshopId: "ws_1", qty: -1 }));
  await assertFails(ownerDb.collection("stockMovements").doc("sm_1").update({ qty: 0 }));
  await assertFails(ownerDb.collection("stockMovements").doc("sm_1").delete());

  await assertSucceeds(ownerDb.collection("auditEvents").doc("aud_1").set({ id: "aud_1", workshopId: "ws_1", action: "CREATED" }));
  await assertFails(ownerDb.collection("auditEvents").doc("aud_1").update({ action: "TAMPERED" }));
  await assertFails(ownerDb.collection("auditEvents").doc("aud_1").delete());

  // Other workshop blocked
  await assertFails(otherWsDb.collection("jobCards").doc("jc_1").get());
  await assertFails(otherWsDb.collection("inventoryItems").doc("part_1").get());
});

test("Workshop HRMS (employees, dailyAttendance, leaveApplications): owner manages, employee reads self", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    ownerDb.collection("dailyAttendance").doc("att_1").set({
      id: "att_1",
      workshopId: "ws_1",
      employeeId: TECH_UID,
      status: "PRESENT",
    })
  );
  await assertSucceeds(
    techDb.collection("leaveApplications").doc("lv_1").set({
      id: "lv_1",
      workshopId: "ws_1",
      employeeId: TECH_UID,
      status: "PENDING",
    })
  );
  await assertSucceeds(techDb.collection("dailyAttendance").doc("att_1").get());
  await assertSucceeds(techDb.collection("leaveApplications").doc("lv_1").get());
  await assertSucceeds(ownerDb.collection("leaveApplications").doc("lv_1").update({ status: "APPROVED" }));

  // Customer cannot touch HRMS
  await assertFails(aliceDb.collection("workshopEmployees").doc(TECH_UID).get());
  await assertFails(aliceDb.collection("dailyAttendance").doc("att_1").get());
  await assertFails(aliceDb.collection("leaveApplications").doc("lv_1").get());
});

// =========================================================================
// 6. PLATFORM SUPER ADMIN ACCESS
// =========================================================================

test("Platform Super Admin email (verified) has global oversight", async () => {
  await seedWorkshopAndStaff();
  const adminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, {
      email: "ssraja2905@gmail.com",
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(adminDb.collection("workshops").doc("ws_1").update({ approvalStatus: "APPROVED" }));
  await assertSucceeds(adminDb.collection("adminAuditLogs").doc("log_1").set({ actionType: "WORKSHOP_APPROVED" }));
  await assertSucceeds(adminDb.collection("broadcasts").doc("bc_1").set({ title: "Monsoon Offer" }));
  await assertSucceeds(adminDb.collection("vehicles").get());
});

// =========================================================================
// 7. NANDHI ONLINE SHOP & ADMIN PRODUCT MANAGEMENT RULES
// =========================================================================

test("Shop: customer reads active products only, direct writes blocked for everyone (Cloud Functions only)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("products").doc("p_active").set({
      id: "p_active",
      name: "Bosch Oil Filter",
      productCode: "BOS-01",
      price: 450,
      mrp: 550,
      stockQty: 10,
      status: "active",
    });
    await db.collection("products").doc("p_draft").set({
      id: "p_draft",
      name: "Draft Air Filter",
      productCode: "DRF-01",
      price: 350,
      mrp: 400,
      stockQty: 5,
      status: "draft",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: "ssraja2905@gmail.com", email_verified: true })
    .firestore();

  // Customer can read active product, denied draft product
  await assertSucceeds(aliceDb.collection("products").doc("p_active").get());
  await assertFails(aliceDb.collection("products").doc("p_draft").get());

  // Admin can read draft & active products
  await assertSucceeds(adminDb.collection("products").doc("p_active").get());
  await assertSucceeds(adminDb.collection("products").doc("p_draft").get());

  // Customer cannot mutate catalog products or admin-only stock ledgers; Admin can manage catalog products
  await assertFails(aliceDb.collection("products").doc("p_active").update({ price: 1 }));
  await assertSucceeds(
    adminDb.collection("products").doc("p_new").set({
      id: "p_new",
      name: "Castrol Oil 1L",
      price: 650,
      stockQty: 10,
      status: "active",
      sellerType: "ADMIN",
    })
  );
  await assertFails(aliceDb.collection("shopStockMovements").doc("mv_1").set({ delta: 5 }));
  await assertSucceeds(adminDb.collection("shopStockMovements").doc("mv_1").set({ delta: 5 }));
});

test("Shop: user-owned carts, wishlists, addresses, and shopOrders strictly isolated", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("shopOrders").doc("ord_alice").set({
      id: "ord_alice",
      customerId: ALICE_UID,
      totalAmount: 950,
      status: "PLACED",
    });
    await db.collection("shopInvoices").doc("ord_alice").set({
      id: "ord_alice",
      customerId: ALICE_UID,
      invoiceNumber: "INV-SHP-001",
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unauthenticated denied
  await assertFails(unauthDb.collection("carts").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("wishlists").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("shopOrders").doc("ord_alice").get());

  // Alice owns her cart, wishlist, and valid delivery address
  await assertSucceeds(
    aliceDb.collection("carts").doc(ALICE_UID).set({
      uid: ALICE_UID,
      items: [{ productId: "p_active", quantity: 2 }],
    })
  );
  await assertSucceeds(
    aliceDb.collection("wishlists").doc(ALICE_UID).set({
      uid: ALICE_UID,
      productIds: ["p_active"],
    })
  );
  await assertSucceeds(
    aliceDb.collection("addresses").doc(ALICE_UID).collection("items").doc("addr_1").set({
      uid: ALICE_UID,
      recipientName: "Alice Customer",
      phone: "9876543210",
      line1: "123 Avinashi Road",
      city: "Coimbatore",
      state: "Tamil Nadu",
      pincode: "641004",
    })
  );

  // Invalid phone / pincode rejected
  await assertFails(
    aliceDb.collection("addresses").doc(ALICE_UID).collection("items").doc("addr_bad").set({
      uid: ALICE_UID,
      recipientName: "Alice",
      phone: "123",
      line1: "123 Road",
      city: "Coimbatore",
      pincode: "000111",
    })
  );

  // Alice reads her own order & invoice; Bob cannot read/write Alice's cart, wishlist, address, order, or invoice
  await assertSucceeds(aliceDb.collection("shopOrders").doc("ord_alice").get());
  await assertSucceeds(aliceDb.collection("shopInvoices").doc("ord_alice").get());
  await assertFails(bobDb.collection("carts").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("carts").doc(ALICE_UID).set({ uid: ALICE_UID, items: [] }));
  await assertFails(bobDb.collection("wishlists").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("addresses").doc(ALICE_UID).collection("items").doc("addr_1").get());
  await assertFails(bobDb.collection("shopOrders").doc("ord_alice").get());
  await assertFails(bobDb.collection("shopInvoices").doc("ord_alice").get());
});

test("Shop: Admin manages productCategories, banners, and shopConfig; Customer read-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: "ssraja2905@gmail.com", email_verified: true })
    .firestore();

  await assertSucceeds(
    adminDb.collection("productCategories").doc("pcat_oil").set({
      name: "Engine Oils",
      slug: "engine-oils",
      iconName: "oil",
      sortOrder: 1,
      isActive: true,
    })
  );
  await assertSucceeds(
    adminDb.collection("banners").doc("b_1").set({
      title: "Monsoon Wiper Sale",
      active: true,
    })
  );
  await assertSucceeds(
    adminDb.collection("shopConfig").doc("default").set({
      freeDeliveryThreshold: 999,
      standardDeliveryCharge: 49,
      expressDeliveryCharge: 129,
    })
  );

  await assertSucceeds(aliceDb.collection("productCategories").doc("pcat_oil").get());
  await assertSucceeds(aliceDb.collection("banners").doc("b_1").get());
  await assertSucceeds(aliceDb.collection("shopConfig").doc("default").get());

  await assertFails(
    aliceDb.collection("productCategories").doc("pcat_hack").set({
      name: "Hacked",
      slug: "hacked",
      isActive: true,
    })
  );
  await assertFails(aliceDb.collection("banners").doc("b_1").update({ title: "Hacked" }));
  await assertFails(aliceDb.collection("shopConfig").doc("default").update({ freeDeliveryThreshold: 0 }));
});

// =========================================================================
// 8. KOTLIN DATA SERVICE CRUD PARITY: USERS, WORKSHOPS, & SERVICES
// =========================================================================

test("DataService Users CRUD: create, get, partial update, immutable createdAt, PII isolation & shadow field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_nandhi", { email: "nandhiapp@gmail.com", email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_admin", { email: "nandhiapp@gmail.com", email_verified: false })
    .firestore();

  const createdTs = new Date(Date.now() - 10000);
  const updatedTs = new Date(Date.now() - 1000);

  // Mirrors UserDocument.toCreateMap(ALICE_UID)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "Alice Kumar",
      email: "alice@example.com",
      phone: "9876543210",
      role: "CUSTOMER",
      authProvider: "GOOGLE",
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );

  // Owner can read own profile; Bob and spoofed unverified admin cannot read or list
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(spoofedAdminDb.collection("users").doc(ALICE_UID).get());

  // Mirrors UserProfileUpdateRequest.toUpdateMap()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Alice K.",
      phone: "9876500000",
      updatedAt: updatedTs,
    })
  );

  // Reject immutable createdAt tamper, future timestamp, shadow ghost field, and self-delete
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updatedTs,
      updatedAt: updatedTs,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isSuperAdmin: true,
      updatedAt: updatedTs,
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).delete());

  // Verified Admin can list and delete users
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).delete());
});

test("DataService Workshops CRUD: partner create/update, approval protection, shadow field & coordinate bounds", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_nandhi", { email: "nandhiapp@gmail.com", email_verified: true })
    .firestore();
  const createdTs = new Date(Date.now() - 10000);
  const updatedTs = new Date(Date.now() - 1000);

  // Mirrors WorkshopDocument.toCreateMap(OWNER_UID) for a new partner workshop (must be PENDING & unverified)
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_new_1").set({
      name: "Sri Murugan Auto Works",
      ownerName: "Murugan",
      ownerUserId: OWNER_UID,
      phone: "9842200011",
      email: "murugan@example.com",
      address: "45 Peelamedu Main Rd",
      locality: "Peelamedu",
      city: "Coimbatore",
      state: "Tamil Nadu",
      pincode: "641004",
      latitude: 11.0283,
      longitude: 77.0028,
      geohash: "t9y0",
      rating: 0,
      reviewCount: 0,
      startingPrice: 499,
      isVerified: false,
      isOpen: true,
      isActive: true,
      isDoorstepAvailable: true,
      openingHours: "08:30 AM - 08:30 PM",
      weeklyHolidays: "Sunday",
      about: "Multi-brand car care",
      amenities: ["Wi-Fi", "AC Lounge"],
      categories: ["cat_mech"],
      gstNumber: "33ABCDE1234F1Z5",
      approvalStatus: "PENDING",
      workingDays: ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"],
      availableTimeSlots: ["09:30 AM - 10:30 AM"],
      disabledTimeSlots: [],
      holidayDates: [],
      isProEnabled: false,
      isShopEnabled: false,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );

  // Partner cannot self-approve on create or update, nor inject ghost fields or bad coordinates
  await assertFails(
    ownerDb.collection("workshops").doc("ws_self_approved").set({
      name: "Auto Approved Hack",
      ownerUserId: OWNER_UID,
      approvalStatus: "APPROVED",
      isVerified: true,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_new_1").update({
      approvalStatus: "APPROVED",
      updatedAt: updatedTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_new_1").update({
      latitude: 199.0,
      updatedAt: updatedTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_new_1").update({
      ghostField: "hack",
      updatedAt: updatedTs,
    })
  );

  // Mirrors WorkshopUpdateRequest.toUpdateMap()
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_new_1").update({
      isOpen: false,
      disabledTimeSlots: ["09:30 AM - 10:30 AM"],
      updatedAt: updatedTs,
    })
  );

  // Mirrors WorkshopFirestoreService queries (approved + city filter)
  await assertSucceeds(
    aliceDb.collection("workshops").where("approvalStatus", "==", "APPROVED").get()
  );

  // Admin approves & can delete workshop; partner cannot delete
  await assertFails(ownerDb.collection("workshops").doc("ws_new_1").delete());
  await assertSucceeds(
    adminDb.collection("workshops").doc("ws_new_1").update({
      approvalStatus: "APPROVED",
      isVerified: true,
      updatedAt: updatedTs,
    })
  );
  await assertSucceeds(adminDb.collection("workshops").doc("ws_new_1").delete());
});

test("DataService Services CRUD: workshop services subcollection & platform services catalog", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherWsDb = testEnv.authenticatedContext(OTHER_WORKSHOP_STAFF_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_nandhi", { email: "nandhiapp@gmail.com", email_verified: true })
    .firestore();
  const createdTs = new Date(Date.now() - 10000);
  const updatedTs = new Date(Date.now() - 1000);

  // Mirrors WorkshopServiceDocument.toCreateMap("ws_1")
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").set({
      workshopId: "ws_1",
      categoryId: "cat_tyres",
      name: "3D Wheel Alignment",
      description: "Computerized 3D wheel alignment & camber inspection",
      durationMinutes: 45,
      standardPrice: 800,
      offerPrice: 650,
      effectivePrice: 650,
      isAvailable: true,
      approvalStatus: "APPROVED",
      isDeleted: false,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );

  // Reject offerPrice > standardPrice, orphan workshop parent, cross-workshop write, and customer write
  await assertFails(
    ownerDb.collection("workshops").doc("ws_1").collection("services").doc("svc_bad_price").set({
      workshopId: "ws_1",
      categoryId: "cat_tyres",
      name: "Invalid Offer Service",
      durationMinutes: 30,
      standardPrice: 500,
      offerPrice: 700,
      effectivePrice: 700,
      isAvailable: true,
      approvalStatus: "APPROVED",
      isDeleted: false,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_nonexistent").collection("services").doc("svc_orphan").set({
      workshopId: "ws_nonexistent",
      categoryId: "cat_mech",
      name: "Orphan Service",
      durationMinutes: 30,
      standardPrice: 500,
      isAvailable: true,
      approvalStatus: "APPROVED",
      isDeleted: false,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );
  await assertFails(
    otherWsDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").update({
      standardPrice: 1,
      updatedAt: updatedTs,
    })
  );
  await assertFails(
    aliceDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").delete()
  );

  // Customer can read & query non-deleted workshop services
  await assertSucceeds(
    aliceDb.collection("workshops").doc("ws_1").collection("services").where("isDeleted", "==", false).get()
  );

  // Mirrors WorkshopServiceUpdateRequest.toUpdateMap() + softDelete + hard delete
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").update({
      standardPrice: 900,
      offerPrice: 700,
      effectivePrice: 700,
      updatedAt: updatedTs,
    })
  );
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").update({
      isDeleted: true,
      isAvailable: false,
      updatedAt: updatedTs,
    })
  );
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_1").collection("services").doc("svc_align").delete()
  );

  // Platform Service Catalog (/services/{serviceId}): Admin CRUD, public read, non-admin write denied
  await assertSucceeds(
    adminDb.collection("services").doc("cat_periodic").set({
      name: "Periodic Maintenance",
      iconName: "build",
      description: "Full oil, filter, and 40-point checkup",
      startingPrice: 1999,
      isPopular: true,
      isActive: true,
      sortOrder: 1,
      createdAt: createdTs,
      updatedAt: createdTs,
    })
  );
  await assertSucceeds(aliceDb.collection("services").where("isActive", "==", true).get());
  await assertFails(ownerDb.collection("services").doc("cat_periodic").update({ startingPrice: 100 }));
  await assertSucceeds(
    adminDb.collection("services").doc("cat_periodic").update({
      startingPrice: 1799,
      updatedAt: updatedTs,
    })
  );
  await assertSucceeds(adminDb.collection("services").doc("cat_periodic").delete());
});

// =============================================================================
// 13. NandhiApp Online Shop & Service Bookings Security Alignment
// =============================================================================
test("Online Shop /products: non-admin reads ONLY active products; Admin and selling workshopId manage", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc("admin_shop").set({
      uid: "admin_shop",
      name: "Admin",
      role: "ADMIN",
    });
    await db.collection("users").doc("partner_ws1").set({
      uid: "partner_ws1",
      name: "Workshop One",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_shop_1",
    });
    await db.collection("users").doc("partner_ws2").set({
      uid: "partner_ws2",
      name: "Workshop Two",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_shop_2",
    });
    await db.collection("products").doc("prod_active").set({
      id: "prod_active",
      name: "Castrol EDGE 5W-40 Synthetic Oil",
      price: 2499,
      mrp: 2999,
      stockQty: 20,
      status: "active",
      sellerType: "ADMIN",
      workshopId: "",
      categoryId: "cat_oils",
    });
    await db.collection("products").doc("prod_draft").set({
      id: "prod_draft",
      name: "Unreleased Brake Kit",
      price: 1850,
      stockQty: 5,
      status: "draft",
      sellerType: "WORKSHOP",
      workshopId: "ws_shop_1",
      categoryId: "cat_brakes",
    });
    await db.collection("products").doc("prod_inactive").set({
      id: "prod_inactive",
      name: "Discontinued Air Filter",
      price: 499,
      stockQty: 0,
      status: "inactive",
      sellerType: "ADMIN",
      workshopId: "",
    });
  });

  const customerDb = testEnv.authenticatedContext("cust_shop_1", { role: "CUSTOMER" }).firestore();
  const partner1Db = testEnv.authenticatedContext("partner_ws1", { role: "WORKSHOP_PARTNER", workshopId: "ws_shop_1" }).firestore();
  const partner2Db = testEnv.authenticatedContext("partner_ws2", { role: "WORKSHOP_PARTNER", workshopId: "ws_shop_2" }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_shop", { role: "ADMIN" }).firestore();

  // Customer can read active product and query where status == "active"
  await assertSucceeds(customerDb.collection("products").doc("prod_active").get());
  await assertSucceeds(customerDb.collection("products").where("status", "==", "active").get());

  // Non-admin customer DENIED reading draft/inactive products or unfiltered collection scan
  await assertFails(customerDb.collection("products").doc("prod_draft").get());
  await assertFails(customerDb.collection("products").doc("prod_inactive").get());
  await assertFails(customerDb.collection("products").get());

  // Customer DENIED creating/updating/deleting products
  await assertFails(
    customerDb.collection("products").doc("prod_hack").set({
      name: "Fake Part",
      price: 100,
      stockQty: 1,
      status: "active",
      sellerType: "ADMIN",
    })
  );

  // Selling workshop partner can read and manage their own workshopId product (even when draft)
  await assertSucceeds(partner1Db.collection("products").doc("prod_draft").get());
  await assertSucceeds(
    partner1Db.collection("products").doc("prod_draft").update({
      status: "active",
      price: 1799,
    })
  );
  // Selling workshop partner DENIED creating product with negative price
  await assertFails(
    partner1Db.collection("products").doc("prod_bad_price").set({
      name: "Negative Price Item",
      price: -50,
      stockQty: 2,
      status: "active",
      sellerType: "WORKSHOP",
      workshopId: "ws_shop_1",
    })
  );
  // Another workshop partner DENIED editing ws_shop_1's product
  await assertFails(
    partner2Db.collection("products").doc("prod_draft").update({
      price: 1,
    })
  );

  // Admin can read and manage all products regardless of status
  await assertSucceeds(adminDb.collection("products").doc("prod_inactive").get());
  await assertSucceeds(adminDb.collection("products").get());
  await assertSucceeds(
    adminDb.collection("products").doc("prod_inactive").update({
      status: "active",
      stockQty: 15,
    })
  );
});

test("Strict Cart Isolation (/carts/{uid}): only matching authenticated UID can read/write/delete", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc("admin_cart_test").set({
      uid: "admin_cart_test",
      name: "Super Admin",
      role: "ADMIN",
    });
    await ctx.firestore().collection("carts").doc("alice_cart").set({
      uid: "alice_cart",
      items: [{ productId: "prod_active", variant: "", quantity: 2 }],
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext("alice_cart", { role: "CUSTOMER" }).firestore();
  const bobDb = testEnv.authenticatedContext("bob_cart", { role: "CUSTOMER" }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_cart_test", { role: "ADMIN" }).firestore();

  // Owner Alice can read, update quantities, and delete her own cart
  await assertSucceeds(aliceDb.collection("carts").doc("alice_cart").get());
  await assertSucceeds(
    aliceDb.collection("carts").doc("alice_cart").set({
      uid: "alice_cart",
      items: [{ productId: "prod_active", variant: "4L", quantity: 3 }],
      couponCode: "NANDHI10",
    })
  );

  // Unauthenticated, Bob, and even Admin DENIED reading/writing/deleting Alice's cart
  await assertFails(unauthDb.collection("carts").doc("alice_cart").get());
  await assertFails(bobDb.collection("carts").doc("alice_cart").get());
  await assertFails(
    bobDb.collection("carts").doc("alice_cart").set({
      uid: "bob_cart",
      items: [],
    })
  );
  await assertFails(bobDb.collection("carts").doc("alice_cart").delete());
  await assertFails(adminDb.collection("carts").doc("alice_cart").get());
  await assertFails(
    adminDb.collection("carts").doc("alice_cart").set({
      uid: "alice_cart",
      items: [],
    })
  );

  // Alice DENIED writing mismatched uid field or injected extra keys or >50 items
  await assertFails(
    aliceDb.collection("carts").doc("alice_cart").set({
      uid: "bob_cart",
      items: [],
    })
  );
  await assertFails(
    aliceDb.collection("carts").doc("alice_cart").set({
      uid: "alice_cart",
      items: [],
      isAdminOverride: true,
    })
  );
  const oversized = Array.from({ length: 51 }, (_, i) => ({ productId: `p_${i}`, quantity: 1 }));
  await assertFails(
    aliceDb.collection("carts").doc("alice_cart").set({
      uid: "alice_cart",
      items: oversized,
    })
  );

  await assertSucceeds(aliceDb.collection("carts").doc("alice_cart").delete());
});

test("Checkout & Orders (/shopOrders/{orderId}) and Service Bookings (/bookings/{bookingId}) alignment", async () => {
  const aliceDb = testEnv.authenticatedContext("alice_buyer", { role: "CUSTOMER" }).firestore();
  const bobDb = testEnv.authenticatedContext("bob_buyer", { role: "CUSTOMER" }).firestore();

  const nowTs = new Date(Date.now() - 1000);

  // Valid checkout order creation tied to customerId == alice_buyer
  await assertSucceeds(
    aliceDb.collection("shopOrders").doc("ord_valid_1").set({
      id: "ord_valid_1",
      orderNumber: "NSH-100201",
      customerId: "alice_buyer",
      customerName: "Alice",
      items: [{ productId: "prod_active", name: "Synthetic Oil", quantity: 2, unitPrice: 2499 }],
      subtotal: 4998,
      discountAmount: 0,
      deliveryCharge: 0,
      totalAmount: 4998,
      status: "PLACED",
      paymentStatus: "PAID",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Customer can read own order; Bob DENIED reading Alice's order
  await assertSucceeds(aliceDb.collection("shopOrders").doc("ord_valid_1").get());
  await assertSucceeds(aliceDb.collection("shopOrders").where("customerId", "==", "alice_buyer").get());
  await assertFails(bobDb.collection("shopOrders").doc("ord_valid_1").get());

  // Customer DENIED forging another customerId, empty items, or negative totalAmount
  await assertFails(
    aliceDb.collection("shopOrders").doc("ord_forged").set({
      customerId: "bob_buyer",
      items: [{ productId: "prod_active", quantity: 1 }],
      subtotal: 500,
      totalAmount: 500,
      status: "PLACED",
      paymentStatus: "PAID",
    })
  );
  await assertFails(
    aliceDb.collection("shopOrders").doc("ord_empty").set({
      customerId: "alice_buyer",
      items: [],
      subtotal: 0,
      totalAmount: 0,
      status: "PLACED",
      paymentStatus: "PAID",
    })
  );
  // Customer DENIED tampering totalAmount after order creation
  await assertFails(
    aliceDb.collection("shopOrders").doc("ord_valid_1").update({
      totalAmount: 1,
    })
  );
  // Customer allowed to cancel own order without altering financial totals
  await assertSucceeds(
    aliceDb.collection("shopOrders").doc("ord_valid_1").update({
      status: "CANCELLED",
      cancellationReason: "Ordered wrong grade",
    })
  );

  // Service booking creation in /bookings/{bookingId}
  await assertSucceeds(
    aliceDb.collection("bookings").doc("bk_service_1").set({
      id: "bk_service_1",
      customerId: "alice_buyer",
      workshopId: "ws_shop_1",
      totalAmount: 1599,
      status: "PENDING",
      isPaid: false,
      paidAmount: 0,
      paymentStatus: "UNPAID",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(aliceDb.collection("bookings").doc("bk_service_1").get());
  await assertFails(bobDb.collection("bookings").doc("bk_service_1").get());
  // Customer cannot self-mark booking as paid
  await assertFails(
    aliceDb.collection("bookings").doc("bk_service_1").update({
      isPaid: true,
      paidAmount: 1599,
    })
  );
});

// =============================================================================
// 14. Admin-Gated Workshop Registrations, Secrets/Mail Lock & Role-Locked Mappings
// =============================================================================
test("Workshop Registrations: validated PENDING create allowed, password/self-approve blocked, Admin-only review, secrets & mail locked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { role: "CUSTOMER" }).firestore();
  const adminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: "ssraja2905@gmail.com", email_verified: true })
    .firestore();

  const refId = "NWP-20261130-123456";
  const nowTs = new Date(Date.now() - 1000);

  // Valid workshop registration submission (NO password, PENDING_VERIFICATION)
  await assertSucceeds(
    unauthDb.collection("workshopRegistrations").doc(refId).set({
      referenceNumber: refId,
      workshopName: "Apex 3D Alignment Hub",
      ownerName: "Karthik Sundar",
      email: "karthik.garage@example.com",
      phone: "+919842211223",
      city: "Coimbatore",
      authProvider: "EMAIL_PASSWORD",
      status: "PENDING_VERIFICATION",
      emailNotificationStatus: "QUEUED",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Reject storing plaintext password or self-approving on create
  await assertFails(
    unauthDb.collection("workshopRegistrations").doc("NWP-20261130-999999").set({
      referenceNumber: "NWP-20261130-999999",
      workshopName: "Bad Garage",
      ownerName: "Hacker",
      email: "bad@example.com",
      phone: "+919842200000",
      password: "plaintext-password",
      status: "PENDING_VERIFICATION",
    })
  );
  await assertFails(
    unauthDb.collection("workshopRegistrations").doc("NWP-20261130-888888").set({
      referenceNumber: "NWP-20261130-888888",
      workshopName: "Self Approved Garage",
      ownerName: "Hacker",
      email: "hack@example.com",
      phone: "+919842200001",
      status: "APPROVED",
    })
  );

  // Unauthenticated and Customer users CANNOT read, update, or delete pending registrations
  await assertFails(unauthDb.collection("workshopRegistrations").doc(refId).get());
  await assertFails(aliceDb.collection("workshopRegistrations").doc(refId).get());
  await assertFails(aliceDb.collection("workshopRegistrations").doc(refId).update({ status: "APPROVED" }));
  await assertFails(aliceDb.collection("workshopRegistrations").doc(refId).delete());

  // Verified Admin CAN read, approve/reject, and delete workshop registrations
  await assertSucceeds(adminDb.collection("workshopRegistrations").doc(refId).get());
  await assertSucceeds(adminDb.collection("workshopRegistrations").doc(refId).update({ status: "APPROVED" }));

  // Server-only secrets and outbound mail queue strictly deny ALL client access (even Admin)
  await assertFails(adminDb.collection("workshopRegistrationSecrets").doc(refId).get());
  await assertFails(adminDb.collection("workshopRegistrationSecrets").doc(refId).set({ initialPassword: "abc" }));
  await assertFails(aliceDb.collection("mail").doc("m_1").set({ to: ["a@b.com"] }));
  await assertFails(adminDb.collection("mail").doc("m_1").get());
});

test("Role-Locked Identity Mappings: customer cannot self-register or switch mapping to WORKSHOP_PARTNER", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { role: "CUSTOMER" }).firestore();

  // Customer can create own CUSTOMER email & phone mapping
  await assertSucceeds(
    aliceDb.collection("email_mappings").doc("alice_at_example_at_com").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      phone: "+919876543210",
      role: "CUSTOMER",
    })
  );
  await assertSucceeds(
    aliceDb.collection("phone_mappings").doc("+919876543210").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      phone: "+919876543210",
      role: "CUSTOMER",
    })
  );

  // Customer CANNOT self-assign WORKSHOP_PARTNER on create or flip role on update
  await assertFails(
    aliceDb.collection("email_mappings").doc("alice2_at_example_at_com").set({
      uid: ALICE_UID,
      email: "alice2@example.com",
      role: "WORKSHOP_PARTNER",
    })
  );
  await assertFails(
    aliceDb.collection("email_mappings").doc("alice_at_example_at_com").update({
      role: "WORKSHOP_PARTNER",
    })
  );
  await assertFails(
    aliceDb.collection("phone_mappings").doc("+919876543210").update({
      role: "WORKSHOP_PARTNER",
    })
  );
});

test("Admin-Approved Workshop Partner Hydration: verified partner with APPROVED email_mappings can initialize users/{uid}", async () => {
  const approvedEmail = "owner.apex@example.com";
  const approvedKey = "owner_at_apex_domain_example_at_com";
  const unapprovedEmail = "unapproved.garage@example.com";
  const nowTs = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("email_mappings").doc(approvedKey).set({
      email: approvedEmail,
      phone: "+919842211223",
      role: "WORKSHOP_PARTNER",
      approvalStatus: "APPROVED",
      workshopId: "ws_approved_101",
    });
  });

  const verifiedPartnerDb = testEnv
    .authenticatedContext("partner_new_101", { email: approvedEmail, email_verified: true })
    .firestore();
  const unverifiedPartnerDb = testEnv
    .authenticatedContext("partner_unverified_101", { email: approvedEmail, email_verified: false })
    .firestore();
  const unapprovedDb = testEnv
    .authenticatedContext("partner_unapproved_102", { email: unapprovedEmail, email_verified: true })
    .firestore();

  // Verified partner whose email was Admin-approved can create their own users/{uid} doc with matching workshopId
  await assertSucceeds(
    verifiedPartnerDb.collection("users").doc("partner_new_101").set({
      uid: "partner_new_101",
      name: "Apex Owner",
      email: approvedEmail,
      phone: "+919842211223",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_approved_101",
      authProvider: "EMAIL_PASSWORD",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Mismatched workshopId, unverified email, or missing Admin approval MUST be denied
  await assertFails(
    verifiedPartnerDb.collection("users").doc("partner_wrong_ws").set({
      uid: "partner_wrong_ws",
      name: "Apex Owner",
      email: approvedEmail,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_other_999",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertFails(
    unverifiedPartnerDb.collection("users").doc("partner_unverified_101").set({
      uid: "partner_unverified_101",
      name: "Apex Owner",
      email: approvedEmail,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_approved_101",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertFails(
    unapprovedDb.collection("users").doc("partner_unapproved_102").set({
      uid: "partner_unapproved_102",
      name: "Fake Partner",
      email: unapprovedEmail,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_approved_101",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
});

// =============================================================================
// 15. Workshop Profile, Banking, Verified Facilities, Owner Name & Withdrawals
// =============================================================================
test("Workshop Profile & Banking: partner with verificationReference can update bankingDetails, amenities/verifiedFacilities, ownerName, location, doorstep, and decrement unsettledEarnings for withdrawals", async () => {
  const nowTs = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workshops").doc("ws_live_1").set({
      id: "ws_live_1",
      name: "Sri Balaji Auto Care",
      ownerName: "Balaji S",
      ownerUserId: OWNER_UID,
      ownerUid: OWNER_UID,
      phone: "9842211223",
      email: "balaji@example.com",
      address: "12 Avinashi Rd",
      locality: "Peelamedu",
      city: "Coimbatore",
      pincode: "641004",
      latitude: 11.0283,
      longitude: 77.0028,
      isVerified: true,
      isOpen: true,
      isDoorstepAvailable: false,
      approvalStatus: "APPROVED",
      verificationReference: "NWP-20261201-556677",
      amenities: ["Free Wi-Fi"],
      verifiedFacilities: ["Free Wi-Fi"],
      unsettledEarnings: 12500,
      createdAt: nowTs,
      updatedAt: nowTs,
    });
    await db.collection("users").doc(OWNER_UID).set({
      id: OWNER_UID,
      uid: OWNER_UID,
      name: "Balaji S",
      email: "balaji@example.com",
      phone: "9842211223",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_live_1",
      partnerApproved: true,
      verificationReference: "NWP-20261201-556677",
      createdAt: nowTs,
      updatedAt: nowTs,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // 1. Banking details patch succeeds
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      bankingDetails: {
        accountHolderName: "Sri Balaji Auto Care",
        accountNumber: "123456789012",
        ifscCode: "HDFC0001234",
        bankName: "HDFC Bank",
        upiId: "balajiauto@okhdfcbank",
        isVerified: true,
      },
      upiId: "balajiauto@okhdfcbank",
      updatedAt: nowTs,
    })
  );

  // 2. Verified facilities & doorstep toggle succeed
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      amenities: ["Free Wi-Fi", "CCTV Monitored Bays", "EV Charging Bay"],
      verifiedFacilities: ["Free Wi-Fi", "CCTV Monitored Bays", "EV Charging Bay"],
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      isDoorstepAvailable: true,
      updatedAt: nowTs,
    })
  );

  // 3. Owner / Managing Partner name & GPS pin-drop location update succeed on both workshops & users
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      ownerName: "Balaji Subramanian",
      address: "99 Race Course Rd, Coimbatore",
      locality: "Race Course",
      city: "Coimbatore",
      pincode: "641018",
      latitude: 11.0018,
      longitude: 76.9629,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).update({
      name: "Balaji Subramanian",
      phone: "9842211223",
      updatedAt: nowTs,
    })
  );

  // 4. Withdrawal: strictly decrementing unsettledEarnings is ALLOWED; inflating or negative is DENIED
  await assertSucceeds(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      unsettledEarnings: 7500,
      updatedAt: nowTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      unsettledEarnings: 50000,
      updatedAt: nowTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      unsettledEarnings: -100,
      updatedAt: nowTs,
    })
  );

  // 5. Partner still cannot tamper with admin-only fields
  await assertFails(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      isVerified: false,
      updatedAt: nowTs,
    })
  );
  await assertFails(
    ownerDb.collection("workshops").doc("ws_live_1").update({
      approvalStatus: "SUSPENDED",
      updatedAt: nowTs,
    })
  );
});

// =============================================================================
// 16. HRMS Staff CRUD & Real-Time Staff Cloud Login Access (/staff_access)
// =============================================================================
test("HRMS Staff CRUD & Staff Cloud Login: owner CRUDs staff + staff_access; staff logs in, links authUid, and accesses workshop CRM/ERP", async () => {
  await seedWorkshopAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherWsDb = testEnv.authenticatedContext(OTHER_WORKSHOP_STAFF_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  const staffEmail = "suresh.mechanic@example.com";
  const staffAccessEmailKey = "email_suresh_at_mechanic_domain_example_at_com";
  const staffUid = "firebase_uid_suresh_99";
  const nowTs = new Date(Date.now() - 1000);

  // 1. Owner creates staff employee doc + staff_access lookup doc
  await assertSucceeds(
    ownerDb.collection("workshopEmployees").doc("emp_suresh_1").set({
      id: "emp_suresh_1",
      workshopId: "ws_1",
      employeeCode: "EMP-105",
      name: "Suresh Mechanic",
      phone: "9842299887",
      email: staffEmail,
      role: "TECHNICIAN",
      isActive: true,
      loginEnabled: true,
      authUid: "",
    })
  );
  await assertSucceeds(
    ownerDb.collection("staff_access").doc(staffAccessEmailKey).set({
      employeeDocId: "emp_suresh_1",
      workshopId: "ws_1",
      name: "Suresh Mechanic",
      email: staffEmail,
      phone: "9842299887",
      role: "TECHNICIAN",
      isActive: true,
      loginEnabled: true,
    })
  );

  // Unauthorized customer & other workshop CANNOT read/write staff_access or workshopEmployees
  await assertFails(aliceDb.collection("staff_access").doc(staffAccessEmailKey).get());
  await assertFails(otherWsDb.collection("staff_access").doc(staffAccessEmailKey).set({
    employeeDocId: "emp_hack",
    workshopId: "ws_1",
    email: staffEmail,
    isActive: true,
    loginEnabled: true,
  }));

  // 2. Authenticated staff user (matching email) reads staff_access, links authUid, creates staff users/{uid}, and accesses ws_1 CRM/ERP
  const staffDb = testEnv
    .authenticatedContext(staffUid, { email: staffEmail, email_verified: true })
    .firestore();

  await assertSucceeds(staffDb.collection("staff_access").doc(staffAccessEmailKey).get());
  await assertSucceeds(staffDb.collection("workshopEmployees").doc("emp_suresh_1").get());
  await assertSucceeds(
    staffDb.collection("workshopEmployees").doc("emp_suresh_1").update({
      authUid: staffUid,
    })
  );
  await assertSucceeds(
    staffDb.collection("users").doc(staffUid).set({
      id: staffUid,
      uid: staffUid,
      name: "Suresh Mechanic",
      email: staffEmail,
      phone: "9842299887",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_1",
      staffEmployeeId: "emp_suresh_1",
      staffRole: "TECHNICIAN",
      isStaffAccount: true,
      authProvider: "GOOGLE",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Staff cannot forge users/{uid} for a different workshopId
  await assertFails(
    staffDb.collection("users").doc("wrong_ws_uid").set({
      id: "wrong_ws_uid",
      uid: "wrong_ws_uid",
      name: "Suresh Mechanic",
      email: staffEmail,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_2",
      staffEmployeeId: "emp_suresh_1",
      staffRole: "TECHNICIAN",
      isStaffAccount: true,
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Once linked, staff can access ws_1 inventory & assigned jobCards, but NOT ws_2
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("inventoryItems").doc("inv_staff_1").set({
      id: "inv_staff_1",
      workshopId: "ws_1",
      name: "Spark Plug",
    });
    await ctx.firestore().collection("inventoryItems").doc("inv_ws2").set({
      id: "inv_ws2",
      workshopId: "ws_2",
      name: "Other Garage Part",
    });
  });
  await assertSucceeds(staffDb.collection("inventoryItems").doc("inv_staff_1").get());
  await assertFails(staffDb.collection("inventoryItems").doc("inv_ws2").get());

  // 3. Owner edits and permanently deletes staff + staff_access
  await assertSucceeds(
    ownerDb.collection("workshopEmployees").doc("emp_suresh_1").update({
      name: "Suresh K. Senior Tech",
      loginEnabled: false,
    })
  );
  await assertSucceeds(ownerDb.collection("staff_access").doc(staffAccessEmailKey).delete());
  await assertSucceeds(ownerDb.collection("workshopEmployees").doc("emp_suresh_1").delete());
});

test("Live Workshop Profile Regression: updates succeed with pre-existing legacy/server fields, ownerUid/email ownership, and stale claims; ghost/admin fields stay blocked", async () => {
  const liveOwnerUid = "live_partner_uid_901";
  const liveEmail = "live.owner@example.com";
  const nowTs = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workshops").doc("ws_live_legacy").set({
      id: "ws_live_legacy",
      name: "Kovai Motors Live",
      ownerName: "Old Owner",
      ownerUid: liveOwnerUid,
      email: liveEmail,
      phone: "9842200099",
      city: "Coimbatore",
      approvalStatus: "APPROVED",
      isVerified: true,
      isOpen: true,
      isDoorstepAvailable: false,
      amenities: [],
      verifiedFacilities: [],
      legacyServerTag: "cloud_fn_v2",
      approvedByAdminEmail: "nandhiapp@gmail.com",
      createdAt: nowTs,
      updatedAt: nowTs,
    });
    await db.collection("users").doc(liveOwnerUid).set({
      id: liveOwnerUid,
      uid: liveOwnerUid,
      name: "Old Owner",
      email: liveEmail,
      phone: "9842200099",
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_live_legacy",
      partnerApproved: true,
      fcmTokens: ["tok_abc_123"],
      lastLoginAt: nowTs,
      createdAt: nowTs,
      updatedAt: nowTs,
    });
  });

  const livePartnerDb = testEnv
    .authenticatedContext(liveOwnerUid, {
      email: liveEmail,
      email_verified: true,
      role: "WORKSHOP_PARTNER",
      workshopId: "ws_live_legacy",
      partnerApproved: false,
    })
    .firestore();

  await assertSucceeds(
    livePartnerDb.collection("workshops").doc("ws_live_legacy").update({
      amenities: ["AC Lounge", "Wi-Fi"],
      verifiedFacilities: ["AC Lounge", "Wi-Fi"],
      updatedAt: nowTs,
    })
  );

  await assertSucceeds(
    livePartnerDb.collection("workshops").doc("ws_live_legacy").update({
      bankingDetails: {
        accountHolderName: "Kovai Motors Live",
        bankName: "SBI",
        accountNumber: "987654321012",
        ifscCode: "SBIN0001234",
        branchName: "RS Puram",
        upiId: "kovai@oksbi",
        isVerified: true,
      },
      upiId: "kovai@oksbi",
      updatedAt: nowTs,
    })
  );

  await assertSucceeds(
    livePartnerDb.collection("workshops").doc("ws_live_legacy").update({
      ownerName: "Senthil Nathan",
      name: "Kovai Motors Live",
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    livePartnerDb.collection("users").doc(liveOwnerUid).update({
      name: "Senthil Nathan",
      updatedAt: nowTs,
    })
  );

  await assertFails(
    livePartnerDb.collection("workshops").doc("ws_live_legacy").update({
      ghostField: "malicious",
      updatedAt: nowTs,
    })
  );
  await assertFails(
    livePartnerDb.collection("workshops").doc("ws_live_legacy").update({
      approvalStatus: "PENDING",
      updatedAt: nowTs,
    })
  );
  await assertFails(
    livePartnerDb.collection("users").doc(liveOwnerUid).update({
      role: "ADMIN",
      updatedAt: nowTs,
    })
  );
});



