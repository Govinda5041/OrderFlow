# OrderFlow

An event-driven order management platform using Java, Spring Boot, Apache Kafka, Redis, PostgreSQL and Docker.

What happens if a payment fails after the last item has been reserved? OrderFlow lets you try it in a small stationery shop. Place a basket, simulate a decline, then watch the order timeline as inventory returns the stock. Each shopper gets a separate history.

![OrderFlow checkout with a declined payment, returned stock and a previous paid order](docs/checkout.png)

## Run on your computer

Install Git and start Docker Desktop with Linux containers and Compose v2. The helper scripts use Python 3.9+ with no extra packages. Java 21 and Maven run inside the application build.

### 1. Get the project

```powershell
git clone https://github.com/Govinda5041/OrderFlow.git
cd OrderFlow
```

### 2. Create local credentials

```powershell
python scripts/setup.py
notepad .env
```

The script creates three random values in a local, ignored file. Keep the value of `ASHA_PASSWORD` handy. Running setup again preserves the file. On macOS or Linux, use `python3` and your preferred text editor. Without Python, copy `.env.example` to `.env` and fill all three fields with different randomly generated values.

### 3. Start the shop

```powershell
docker compose up --build -d
docker compose ps
docker compose logs -f api
```

Wait for `Started OrderFlow`, then press Ctrl+C to leave the log view. Open [the local shop](http://127.0.0.1:8080), choose **asha** and enter the value of `ASHA_PASSWORD`. The first build downloads several images.

### 4. Try three outcomes

| Action | Expected timeline |
| --- | --- |
| Order a notebook and a pen for ₹360 | Submitted → Reserved → Paid |
| Select **Simulate a declined payment** and submit again | Submitted → Reserved → Declined → Cancelled |
| Put nine canvas totes in the basket. A new shop has eight. | Submitted → Sold out |

Select a past order to inspect its timeline. Sign out and choose **ravi** with `RAVI_PASSWORD` to see the other account's history. Payments are simulated. Notifications go to `docker compose logs notification`.

### 5. Stop when finished

```powershell
docker compose down
```

Named volumes preserve the database, Kafka log and Redis inventory. The next start can use `docker compose up -d`. Keep your original database password while reusing the volume.

## How the application fits together

One Spring Boot jar runs in four separate processes, selected by profile. Kafka routes events by order ID. All four processes consume the same topic in separate consumer groups.

| Profile | Responsibility | Code |
| --- | --- | --- |
| `api` | Sign-in, catalogue pricing, order storage, pending event delivery and status history | [CheckoutController](src/main/java/dev/orderflow/api/CheckoutController.java) · [OrderRelay](src/main/java/dev/orderflow/api/OrderRelay.java) |
| `inventory` | Reserve the whole basket or reject it. Return units after a decline. | [InventoryWorker](src/main/java/dev/orderflow/workers/InventoryWorker.java) · [Redis script](src/main/resources/redis/stock.lua) |
| `payment` | Apply a deterministic payment outcome to a reservation | [PaymentWorker](src/main/java/dev/orderflow/workers/PaymentWorker.java) |
| `notification` | Log final outcomes without buyer credentials | [NotificationWorker](src/main/java/dev/orderflow/workers/NotificationWorker.java) |

Read the [code walkthrough](docs/walkthrough.md) for session handling, a sample request, the state machine and what happens if a worker restarts halfway through checkout.

## Verify the behavior

- **Unit tests** run during the Docker build. With JDK 21 and Maven 3.9 installed, use `mvn clean verify` to run them locally.
- **Integration checks** use the running shop. Run `python scripts/smoke.py` to check sign-in, request validation, buyer isolation, duplicate submissions and all three outcomes. This consumes one pen and needs at least one in stock.
- **Optional stock test** runs against a fresh supply of eight totes. Run `python scripts/stock_test.py` once. It verifies compensation, tests ten simultaneous retries, then consumes all eight totes in ten competing checkouts. Two should finish sold out.

## Scope and credit

This local demo uses two in-memory accounts, one Kafka broker and a simulated payment provider. Keep it on a development machine. It does not process real card details or send external messages.

The four-service exercise was inspired by [Abhash Kumar’s Distributed Order Management System](https://github.com/AbhashK1/Distributed-Order-Management-System). OrderFlow is a separate implementation with its own API, event contracts, tests and user interface.
