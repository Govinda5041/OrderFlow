# Trace one checkout

Start with [the local setup](../README.md#run-on-your-computer). Sign in as Asha and select one notebook, one pen and **Simulate a declined payment**. Open the browser Network panel before selecting **Place order**. Keep session and CSRF values private.

## 1. Where the identity comes from

[WebSecurity](../src/main/java/dev/orderflow/api/WebSecurity.java) creates two in-memory shopper accounts. At startup it reads the two shopper passwords from environment variables and creates BCrypt hashes for Spring Security. The original local values remain in the ignored `.env` file and the API's environment. The PostgreSQL password is a separate credential used by the API to connect to its database.

- [LoginPage](../src/main/java/dev/orderflow/api/LoginPage.java) renders the form with a CSRF token. The browser posts the selected username, password and token to `/login`.
- Spring Security verifies the login and associates the authenticated shopper with the server session. The browser sends an HTTP-only session cookie on subsequent requests. This demo has no JWT issuer or refresh-token flow.
- [shop.js](../src/main/resources/static/shop.js) fetches `GET /api/session` after sign-in to obtain the buyer name, catalogue and a fresh CSRF token. It includes that token in the `X-CSRF-TOKEN` header on checkout and as a hidden form field on logout.
- [CheckoutController](../src/main/java/dev/orderflow/api/CheckoutController.java) uses `principal.getName()` as the buyer. [OrderStore](../src/main/java/dev/orderflow/api/OrderStore.java) restricts reads by buyer, including lookups by order ID. A missing order and another buyer's order both return 404.
- `POST /logout` ends the session. Sessions also expire after 30 minutes of inactivity or an API restart. The [configuration](../src/main/resources/application.yml) sets the timeout and cookie options.

## 2. The order request

The browser sends a new UUID in `Idempotency-Key` for a new checkout. This is an example of the JSON body sent to `POST /api/orders`.

```json
{
  "items": { "NOTE": 1, "PEN": 1 },
  "simulateDecline": true
}
```

The [catalogue](../src/main/java/dev/orderflow/domain/Catalogue.java) checks product codes and quantities, then calculates ₹240 + ₹120 = ₹360. The API stores the original order payload and its first history row in one PostgreSQL transaction. A 202 response means the order was accepted for processing. Its payment outcome is still pending.

| Request | What to inspect |
| --- | --- |
| `GET /api/session` | The authenticated shopper and products. An anonymous request returns 401. |
| `POST /api/orders` | The order UUID and server total. A missing CSRF token returns 403. An invalid quantity returns 400. |
| `GET /api/orders?page=0` | Up to 20 orders belonging to this shopper, newest first. The `X-Has-More` response header is `true` when another page exists. |
| `GET /api/orders/{id}` | The order and a chronological list of recorded stages. |

The [database constraint](../src/main/resources/schema.sql) makes the buyer and key pair unique. A retry of the same basket returns the existing ID. Changing the basket or payment simulation flag while reusing that key returns 409. The page keeps the key after a failed request until a checkout succeeds or a different basket is submitted. Reloading the page clears that in-memory key.

## 3. Follow the event

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED
    SUBMITTED --> SOLD_OUT: Insufficient stock
    SUBMITTED --> RESERVED: Basket reserved
    RESERVED --> PAID: Approved
    RESERVED --> DECLINED: Declined
    DECLINED --> CANCELLED: Stock returned
```

1. [OrderRelay](../src/main/java/dev/orderflow/api/OrderRelay.java) selects a pending order with a row lock. [OrderStream](../src/main/java/dev/orderflow/messaging/OrderStream.java) publishes to `orderflow.lifecycle.v1` keyed by order UUID. The relay marks the row published after the broker acknowledges the write.
2. [InventoryWorker](../src/main/java/dev/orderflow/workers/InventoryWorker.java) runs [one Lua script](../src/main/resources/redis/stock.lua) in Redis. It checks every product before decrementing any counter. A shortfall rejects the complete basket. A successful reservation triggers payment.
3. [PaymentWorker](../src/main/java/dev/orderflow/workers/PaymentWorker.java) sees the simulation flag and emits `DECLINED`. Inventory restores the units and emits `CANCELLED`. A successful payment instead leaves those units sold.
4. The API accepts transitions defined by [Stage](../src/main/java/dev/orderflow/domain/Stage.java) under a row lock. The page polls pending orders and displays the recorded steps. [NotificationWorker](../src/main/java/dev/orderflow/workers/NotificationWorker.java) logs the terminal outcome.

## 4. Try a worker outage

Run this experiment while the shop is running and there are pens in stock.

```powershell
docker compose stop payment
```

Submit one pen without simulating a decline. The timeline should reach **Reserved** and stay there. Restart the worker and follow the notification logs.

```powershell
docker compose start payment
docker compose logs -f notification
```

The payment group can consume the pending reservation and emit `PAID`. Press Ctrl+C to exit the logs.

## 5. Failure modes and limits

- **Duplicate messages.** A crash between a Kafka acknowledgement and the database update can publish an order twice. The Redis decision key prevents repeated stock changes. The order state machine ignores duplicate or backward transitions. Terminal log messages may repeat.
- **Ordering.** Events for one order use the same Kafka key. Each worker processes its own group and waits for the next event to be acknowledged before returning. Different orders can be processed independently.
- **Local scope.** The API polls one pending row at a time. The sample uses one broker, plaintext internal connections and no external identity provider. Decision keys have no expiry. Retriable listener failures keep retrying and can delay a partition. A production design would need retention and recovery policies, monitoring and an idempotent payment provider.
- **Troubleshooting.** Inspect `docker compose ps` and `docker compose logs --tail=80 api inventory payment notification`. A stored database volume retains its original password. If you changed `.env`, restore the matching value. If a tote purchase reports sold out, check earlier paid orders before retrying.
