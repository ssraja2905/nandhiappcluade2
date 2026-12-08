const test = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");

const rulesPath = path.resolve(__dirname, "../../firestore.rules");
const fallbackPath = path.resolve(process.cwd(), "firestore.rules");
const rules = fs.readFileSync(fs.existsSync(fallbackPath) ? fallbackPath : rulesPath, "utf8");

test("Firestore Zero-Trust Security Rules Validation Suite", async (t) => {
  await t.test("Validates rules structure and helpers", () => {
    assert(rules.includes("isAdmin()"), "Must contain isAdmin() helper");
    assert(
      rules.includes("request.auth.token.get('role', '')"),
      "Must enforce token.role claims via tokenRole()"
    );
    assert(rules.includes("isWorkshopStaff"), "Must scope staff by workshopId");
    assert(rules.includes("inventoryItems"), "Must support inventoryItems collection");
    assert(rules.includes("workshopExpenses"), "Must support workshopExpenses collection");
    assert(rules.includes("broadcasts"), "Must protect broadcasts collection");
    assert(rules.includes("services"), "Must protect services collection");
    assert(rules.includes("match /products/{productId}"), "Must protect Shop products collection");
    assert(rules.includes("match /shopOrders/{orderId}"), "Must protect Shop orders collection");
    assert(rules.includes("match /carts/{uid}"), "Must protect user-owned carts");
  });

  await t.test("Validates role authorization logic", () => {
    // Assert user self-management cannot mutate roles to ADMIN
    assert(
      rules.includes("incoming().role == existing().get('role', 'CUSTOMER')"),
      "Users must not be allowed to elevate their own role"
    );
    // Assert workshop isolation
    assert(
      rules.includes("tokenWorkshopId() == workshopId"),
      "Workshop data access must be isolated to workshopId token claim"
    );
    // Assert customer cannot mark booking paid
    assert(
      rules.includes("incoming().isPaid == existing().get('isPaid', false)") &&
        rules.includes("incoming().paymentStatus == existing().get('paymentStatus', '')") &&
        rules.includes("incoming().paidAmount == existing().get('paidAmount', 0)"),
      "Booking payment fields must not be mutable by customer"
    );
    // Assert Shop products, orders, stock movements, invoices disallow direct client writes
    assert(
      rules.includes("allow write: if false;"),
      "Server-authoritative collections must block direct client writes"
    );
  });

  // If a real Firestore emulator is explicitly configured via environment variable
  if (process.env.FIRESTORE_EMULATOR_HOST) {
    await t.test("Live emulator rules tests", async () => {
      const { initializeTestEnvironment, assertFails } = require("@firebase/rules-unit-testing");
      const [host, port] = process.env.FIRESTORE_EMULATOR_HOST.split(":");
      const testEnv = await initializeTestEnvironment({
        projectId: process.env.GCP_PROJECT || "demo-no-project",
        firestore: {
          rules: rules,
          host: host,
          port: parseInt(port, 10),
        },
      });

      const customerContext = testEnv.authenticatedContext("cust_1", { role: "customer" });
      const db = customerContext.firestore();
      await assertFails(
        db.collection("users").doc("cust_1").set({
          email: "attacker@gmail.com",
          role: "admin",
        })
      );
      await testEnv.cleanup();
    });
  }
});
