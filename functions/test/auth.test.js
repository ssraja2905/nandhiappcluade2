const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const { normalizePhoneVariants, selectPrimaryUid } = require("../lib/auth");

describe("Unified Auth Helpers", () => {
  it("normalizes Indian 10-digit and +91 numbers consistently", () => {
    const a = normalizePhoneVariants("9965581678");
    const b = normalizePhoneVariants("+91 99655-81678");
    assert.equal(a.e164, "+919965581678");
    assert.equal(a.digits10, "9965581678");
    assert.equal(b.e164, "+919965581678");
    assert.ok(b.variants.includes("9965581678"));
    assert.ok(b.variants.includes("+919965581678"));
  });

  it("prioritizes existing email-backed account over newly created phone-only account", () => {
    const primary = selectPrimaryUid(
      [
        {
          uid: "ckHknC5RoGauj4hZ2wrM61qOg063",
          email: null,
          displayName: "User 1678",
          hasRealProfile: false,
          createdAtMs: 2000,
        },
        {
          uid: "DQG7LCZUYAe1iGp6pg263zpKKJC3",
          email: "ssraja2905@gmail.com",
          displayName: "Raja Prasanna",
          hasRealProfile: true,
          createdAtMs: 1000,
        },
      ],
      "ckHknC5RoGauj4hZ2wrM61qOg063"
    );
    assert.equal(primary, "DQG7LCZUYAe1iGp6pg263zpKKJC3");
  });

  it("treats synthetic @nandhiapp.co.in phone email as lower priority than real email", () => {
    const primary = selectPrimaryUid(
      [
        {
          uid: "phone_only_uid",
          email: "919965581678@nandhiapp.co.in",
          displayName: "User 1678",
          hasRealProfile: false,
          createdAtMs: 500,
        },
        {
          uid: "real_email_uid",
          email: "ssraja2905@gmail.com",
          displayName: "Raja Prasanna",
          hasRealProfile: true,
          createdAtMs: 1500,
        },
      ],
      "phone_only_uid"
    );
    assert.equal(primary, "real_email_uid");
  });
});
