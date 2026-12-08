const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "vinoth92.08@gmail.com";
const ALICE_UID = "alice_customer_1";
const BOB_UID = "bob_customer_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function adminContext(emailVerified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: emailVerified,
  });
}

function validCategoryPayload(overrides = {}) {
  const ts = pastDate(3000);
  return {
    nameEn: "Masala Powders",
    nameTa: "மசாலா பொடிகள்",
    sortOrder: 1,
    active: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validProductPayload(categoryId = "cat_masala", overrides = {}) {
  const ts = pastDate(3000);
  return {
    categoryId,
    nameEn: "Kulambu Masala",
    nameTa: "குழம்பு மசாலா",
    descriptionEn: "Authentic Pattukkottai homemade kulambu masala.",
    descriptionTa: "பாரம்பரிய பட்டுக்கோட்டை வீட்டு குழம்பு மசாலா.",
    imageUrl: "drawable:kulambu_masala",
    active: true,
    featured: true,
    variants: [
      { label: "100g", price: 20, stock: 50, available: true },
      { label: "200g", price: 40, stock: 40, available: true },
      { label: "500g", price: 100, stock: 25, available: true },
      { label: "1kg", price: 200, stock: 15, available: true },
    ],
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validOrderPayload(userId = ALICE_UID, overrides = {}) {
  const ts = pastDate(2000);
  return {
    userId,
    customerName: "Karthik Sundaram",
    customerPhone: "+91 98765 43210",
    deliveryAddress: "12 Main Road, Pattukkottai, Tamil Nadu 614601",
    items: [
      {
        productId: "prod_kulambu",
        productNameEn: "Kulambu Masala",
        productNameTa: "குழம்பு மசாலா",
        weightLabel: "200g",
        unitPrice: 40,
        quantity: 2,
        lineTotal: 80,
      },
    ],
    subtotal: 80,
    deliveryCharge: 30,
    totalAmount: 110,
    status: "NEW",
    languageCode: "ta",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validDeliverySettingsPayload(overrides = {}) {
  return {
    deliveryCharge: 30,
    freeDeliveryAbove: 499,
    homeDeliveryEnabled: true,
    serviceAreaEn: "Pattukkottai & Nearby Villages",
    serviceAreaTa: "பட்டுக்கோட்டை மற்றும் அருகிலுள்ள பகுதிகள்",
    businessAddressEn: "Keelapalaiyam, Pattukkottai, Tamil Nadu, India",
    businessAddressTa: "கீழப்பாளையம், பட்டுக்கோட்டை, தமிழ்நாடு, இந்தியா",
    whatsappNumber: "+91 91235 61239",
    updatedAt: pastDate(2000),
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("categories").where("active", "==", true).get());
  await assertFails(unauthDb.collection("products").where("active", "==", true).get());
  await assertFails(unauthDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("store_settings").doc("delivery").get());
  await assertFails(unauthDb.collection("categories").doc("cat_1").set(validCategoryPayload()));
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  const spoofDb = adminContext(false).firestore();
  await assertFails(spoofDb.collection("categories").doc("cat_masala").set(validCategoryPayload()));
  await assertFails(spoofDb.collection("store_settings").doc("delivery").set(validDeliverySettingsPayload()));
});

test("Verified admin can CRUD categories, products with weight variants, and delivery settings", async () => {
  const adminDb = adminContext(true).firestore();

  // Create category
  await assertSucceeds(adminDb.collection("categories").doc("cat_masala").set(validCategoryPayload()));

  // Update category (preserving createdAt)
  await assertSucceeds(
    adminDb.collection("categories").doc("cat_masala").update({
      nameEn: "Authentic Masalas",
      updatedAt: pastDate(1000),
    })
  );

  // Create product referencing existing category
  await assertSucceeds(
    adminDb.collection("products").doc("prod_kulambu").set(validProductPayload("cat_masala"))
  );

  // Product referencing missing category must fail
  await assertFails(
    adminDb.collection("products").doc("prod_orphan").set(validProductPayload("missing_cat"))
  );

  // Update product price/variants & toggle active
  await assertSucceeds(
    adminDb.collection("products").doc("prod_kulambu").update({
      active: false,
      variants: [{ label: "100g", price: 25, stock: 30, available: true }],
      updatedAt: pastDate(500),
    })
  );

  // Admin can list all products (including disabled)
  await assertSucceeds(adminDb.collection("products").get());

  // Admin can write delivery settings
  await assertSucceeds(
    adminDb.collection("store_settings").doc("delivery").set(validDeliverySettingsPayload())
  );

  // Delete product
  await assertSucceeds(adminDb.collection("products").doc("prod_kulambu").delete());
});

test("Customer can browse active catalog and delivery settings, but cannot modify catalog or see disabled items", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("categories").doc("cat_masala").set(validCategoryPayload({ active: true }));
    await db.collection("categories").doc("cat_hidden").set(validCategoryPayload({ active: false }));
    await db.collection("products").doc("prod_active").set(validProductPayload("cat_masala", { active: true }));
    await db.collection("products").doc("prod_disabled").set(validProductPayload("cat_masala", { active: false }));
    await db.collection("store_settings").doc("delivery").set(validDeliverySettingsPayload());
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Filtered active queries succeed (mirrors Kotlin ProductRepository)
  await assertSucceeds(aliceDb.collection("categories").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("products").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("store_settings").doc("delivery").get());

  // Unfiltered queries & disabled doc reads fail
  await assertFails(aliceDb.collection("products").get());
  await assertFails(aliceDb.collection("products").doc("prod_disabled").get());

  // Customer cannot mutate catalog, settings, or admins
  await assertFails(aliceDb.collection("products").doc("prod_hack").set(validProductPayload("cat_masala")));
  await assertFails(aliceDb.collection("products").doc("prod_active").update({ active: false, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("store_settings").doc("delivery").update({ deliveryCharge: 0, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ email: "a@b.com", createdAt: pastDate(500) }));
});

test("Orders enforce strict PII isolation, schema checks, and admin status management", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext(true).firestore();

  // Alice creates valid order (NO @DocumentId id key)
  await assertSucceeds(aliceDb.collection("orders").doc("order_1").set(validOrderPayload(ALICE_UID)));

  // Reject order with spoofed userId, non-NEW status, future timestamp, or ghost id field
  await assertFails(aliceDb.collection("orders").doc("order_spoof").set(validOrderPayload(BOB_UID)));
  await assertFails(aliceDb.collection("orders").doc("order_status").set(validOrderPayload(ALICE_UID, { status: "DELIVERED" })));
  await assertFails(
    aliceDb.collection("orders").doc("order_future").set(
      validOrderPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
  await assertFails(
    aliceDb.collection("orders").doc("order_ghost").set({
      ...validOrderPayload(ALICE_UID),
      id: "order_ghost",
    })
  );

  // Alice can read & list only her own orders
  await assertSucceeds(aliceDb.collection("orders").doc("order_1").get());
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());

  // Bob cannot read Alice's order (PII protection)
  await assertFails(bobDb.collection("orders").doc("order_1").get());
  await assertFails(bobDb.collection("orders").where("userId", "==", ALICE_UID).get());

  // Customer cannot update order status
  await assertFails(
    aliceDb.collection("orders").doc("order_1").update({
      status: "CONFIRMED",
      updatedAt: pastDate(500),
    })
  );

  // Admin can list all orders and update fulfillment status
  await assertSucceeds(adminDb.collection("orders").get());
  await assertSucceeds(
    adminDb.collection("orders").doc("order_1").update({
      status: "CONFIRMED",
      updatedAt: pastDate(500),
    })
  );

  // Admin cannot mutate immutable userId or createdAt or inject ghost field
  await assertFails(
    adminDb.collection("orders").doc("order_1").update({
      userId: BOB_UID,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    adminDb.collection("orders").doc("order_1").update({
      status: "PACKED",
      ghostField: true,
      updatedAt: pastDate(400),
    })
  );
});
