const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";
const COMP_ID = "comp_alpha_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

async function seedCompany(uid, companyId = COMP_ID) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(uid).collection("companies").doc(companyId).set({
      userId: uid,
      name: "Apex Traders LLP",
      gstin: "27AABCU9603R1ZM",
      stateCode: "27",
      stateName: "Maharashtra",
      invoicePrefix: "INV-",
      quotationPrefix: "QTN-",
      purchasePrefix: "PUR-",
      nextInvoiceNumber: 1,
      nextQuotationNumber: 1,
      nextPurchaseNumber: 1,
      createdAt: pastTime(10000),
      updatedAt: pastTime(10000),
    });
  });
}

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("companies").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).set({
      userId: ALICE_UID,
      name: "Unauth Co",
      stateCode: "27",
      stateName: "Maharashtra",
      invoicePrefix: "INV-",
      quotationPrefix: "QTN-",
      purchasePrefix: "PUR-",
      nextInvoiceNumber: 1,
      nextQuotationNumber: 1,
      nextPurchaseNumber: 1,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update of activeCompanyId
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      activeCompanyId: COMP_ID,
      updatedAt: pastTime(500),
    })
  );

  // Reject ghost field & cross-user read/write
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(200),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastTime() }));
});

test("Company create, bank details & logo update, and @DocumentId `id` rejection", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).set({
      userId: ALICE_UID,
      name: "Friends Infotech",
      gstin: "29ABCDE1234F1Z5",
      stateCode: "29",
      stateName: "Karnataka",
      invoicePrefix: "INV-",
      quotationPrefix: "QTN-",
      purchasePrefix: "PUR-",
      nextInvoiceNumber: 1,
      nextQuotationNumber: 1,
      nextPurchaseNumber: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update bank details and logo
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).update({
      bankName: "HDFC Bank",
      accountNumber: "50200012345678",
      ifscCode: "HDFC0000123",
      logoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: pastTime(500),
    })
  );

  // Reject @DocumentId `id` field inside document body
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("companies").doc("comp_with_id").set({
      id: "comp_with_id",
      userId: ALICE_UID,
      name: "Bad Co",
      stateCode: "27",
      stateName: "Maharashtra",
      invoicePrefix: "INV-",
      quotationPrefix: "QTN-",
      purchasePrefix: "PUR-",
      nextInvoiceNumber: 1,
      nextQuotationNumber: 1,
      nextPurchaseNumber: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("companies").doc("comp_future").set({
      userId: ALICE_UID,
      name: "Future Co",
      stateCode: "27",
      stateName: "Maharashtra",
      invoicePrefix: "INV-",
      quotationPrefix: "QTN-",
      purchasePrefix: "PUR-",
      nextInvoiceNumber: 1,
      nextQuotationNumber: 1,
      nextPurchaseNumber: 1,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot list or read Alice's companies
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("companies").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).get());
});

test("Orphan check: cannot create party or inventory under missing company", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastTime();
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("companies").doc("missing_co").collection("parties").doc("p1").set({
      userId: ALICE_UID,
      companyId: "missing_co",
      name: "Orphan Party",
      partyType: "CUSTOMER",
      stateCode: "27",
      stateName: "Maharashtra",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Parties, Inventory, StockMovements, Invoices, Quotations, and Purchases parity tests", async () => {
  await seedCompany(ALICE_UID);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const compRef = alice.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID);
  const now = pastTime();

  // 1. Party
  await assertSucceeds(
    compRef.collection("parties").doc("party_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      name: "Metro Retail Pvt Ltd",
      partyType: "CUSTOMER",
      gstin: "27AAACM1234B1Z9",
      stateCode: "27",
      stateName: "Maharashtra",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(compRef.collection("parties").get());

  // 2. Inventory & StockMovement
  await assertSucceeds(
    compRef.collection("inventory").doc("item_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      name: "Thermal Printer 80mm",
      hsnCode: "8443",
      unit: "PCS",
      salePrice: 4500.0,
      purchasePrice: 3200.0,
      gstRate: 18.0,
      currentStock: 10.0,
      minStockAlert: 3.0,
      taxInclusive: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    compRef.collection("inventory").doc("item_1").update({
      currentStock: 15.0,
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    compRef.collection("stockMovements").doc("mov_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      itemId: "item_1",
      itemName: "Thermal Printer 80mm",
      movementType: "STOCK_IN",
      quantityDelta: 5.0,
      balanceAfter: 15.0,
      note: "Opening restock",
      createdAt: now,
    })
  );

  // 3. Invoice (B2B intra-state CGST + SGST)
  const lineItem = {
    itemId: "item_1",
    name: "Thermal Printer 80mm",
    hsnCode: "8443",
    unit: "PCS",
    quantity: 2.0,
    rate: 4500.0,
    discountPercent: 0.0,
    gstRate: 18.0,
    cessRate: 0.0,
    taxableAmount: 9000.0,
    cgstAmount: 810.0,
    sgstAmount: 810.0,
    igstAmount: 0.0,
    cessAmount: 0.0,
    totalAmount: 10620.0,
  };
  await assertSucceeds(
    compRef.collection("invoices").doc("inv_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      invoiceNumber: "INV-0001",
      dateMillis: Date.now() - 5000,
      partyId: "party_1",
      partyName: "Metro Retail Pvt Ltd",
      partyGstin: "27AAACM1234B1Z9",
      placeOfSupplyCode: "27",
      placeOfSupplyName: "Maharashtra",
      supplyCategory: "B2B",
      interState: false,
      reverseCharge: false,
      items: [lineItem],
      taxableTotal: 9000.0,
      cgstTotal: 810.0,
      sgstTotal: 810.0,
      igstTotal: 0.0,
      cessTotal: 0.0,
      roundOff: 0.0,
      grandTotal: 10620.0,
      paidAmount: 0.0,
      paymentStatus: "UNPAID",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    compRef.collection("invoices").doc("inv_1").update({
      paidAmount: 10620.0,
      paymentStatus: "PAID",
      updatedAt: pastTime(400),
    })
  );

  // 4. Quotation + terminal CONVERTED lock
  await assertSucceeds(
    compRef.collection("quotations").doc("qtn_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      quotationNumber: "QTN-0001",
      dateMillis: Date.now() - 5000,
      partyName: "Metro Retail Pvt Ltd",
      placeOfSupplyCode: "27",
      placeOfSupplyName: "Maharashtra",
      interState: false,
      items: [lineItem],
      taxableTotal: 9000.0,
      cgstTotal: 810.0,
      sgstTotal: 810.0,
      igstTotal: 0.0,
      cessTotal: 0.0,
      roundOff: 0.0,
      grandTotal: 10620.0,
      status: "ACCEPTED",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    compRef.collection("quotations").doc("qtn_1").update({
      status: "CONVERTED",
      convertedInvoiceId: "inv_1",
      updatedAt: pastTime(300),
    })
  );
  // Once CONVERTED, further edits are blocked
  await assertFails(
    compRef.collection("quotations").doc("qtn_1").update({
      status: "DRAFT",
      updatedAt: pastTime(100),
    })
  );

  // 5. Purchase Entry
  await assertSucceeds(
    compRef.collection("purchases").doc("pur_1").set({
      userId: ALICE_UID,
      companyId: COMP_ID,
      billNumber: "PUR-0001",
      supplierInvoiceNo: "SUP-991",
      dateMillis: Date.now() - 5000,
      partyName: "Distributor Tech",
      partyGstin: "29AAACD1234E1Z1",
      placeOfSupplyCode: "29",
      placeOfSupplyName: "Karnataka",
      supplyCategory: "B2B",
      interState: true,
      itcEligible: true,
      items: [lineItem],
      taxableTotal: 6400.0,
      cgstTotal: 0.0,
      sgstTotal: 0.0,
      igstTotal: 1152.0,
      cessTotal: 0.0,
      roundOff: 0.0,
      grandTotal: 7552.0,
      paidAmount: 7552.0,
      paymentStatus: "PAID",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot access any of Alice's subcollections
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).collection("invoices").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("companies").doc(COMP_ID).collection("purchases").get());
});
