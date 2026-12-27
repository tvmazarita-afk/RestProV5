import http from "k6/http";
import { check, sleep } from "k6";
import { Counter } from "k6/metrics";

// Run only against a dedicated test deployment/database.
// Every successful iteration creates a real test order and customer record.
const createdOrders = new Counter("restpro_test_orders_created");

export const options = {
  stages: [
    { duration: "30s", target: 1 },
    { duration: "30s", target: 5 },
    { duration: "30s", target: 10 },
    { duration: "30s", target: 20 },
    { duration: "30s", target: 30 },
    { duration: "30s", target: 0 },
  ],
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<2500"],
  },
};

const baseUrl = (__ENV.BASE_URL || "").replace(/\/$/, "");
const tenant = __ENV.TENANT || "syrian-house";
const itemId = __ENV.ITEM_ID || "";
const deliveryFeeId = __ENV.DELIVERY_FEE_ID || "";

function uuidForIteration() {
  const suffix = (__VU * 100000000 + __ITER).toString(16).padStart(12, "0").slice(-12);
  return `00000000-0000-4000-8000-${suffix}`;
}

export default function () {
  if (!baseUrl || !itemId) {
    throw new Error("Set BASE_URL and ITEM_ID before running the load test.");
  }

  const fields = {
    name: "RestPro Load Test",
    phone: `099${String(__VU).padStart(4, "0")}${String(__ITER).padStart(6, "0")}`,
    address: "TEST ONLY - delete after load test",
    paymentMethod: "cash",
    notes: "AUTOMATED LOAD TEST - NOT A REAL CUSTOMER ORDER",
    clientOrderId: uuidForIteration(),
    items: JSON.stringify([{ itemId, quantity: 1 }]),
  };
  if (deliveryFeeId) fields.deliveryFeeId = deliveryFeeId;

  const response = http.post(
    `${baseUrl}/api/customer/v1/orders?tenant=${encodeURIComponent(tenant)}`,
    fields
  );

  const accepted = check(response, {
    "order accepted or safely deduplicated": (r) => r.status === 201 || r.status === 200,
  });
  if (accepted) createdOrders.add(1);

  sleep(1);
}
