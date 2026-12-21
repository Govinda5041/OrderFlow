# OrderFlow
An event-driven order management platform using Java, Spring Boot, Apache Kafka, Redis, PostgreSQL and Docker.

OrderFlow is a local Java 21 and Spring Boot demo of checkout across four processes. A shopper submits a basket, inventory reserves stock, a simulated payment succeeds or declines, and a notification worker logs the result. The order history belongs to the signed-in shopper.

## Design goals

- Calculate the total on the server from a small catalogue priced in Indian rupees.
- Keep the order and its pending event in one PostgreSQL transaction.
- Use Kafka for delivery and make Redis stock changes safe to retry.
- Return reserved units when payment is declined.
- Give the browser a way to inspect order status without needing access to Kafka.

## Acknowledgement

The four-service exercise was inspired by [Abhash Kumar’s Distributed Order Management System](https://github.com/AbhashK1/Distributed-Order-Management-System). OrderFlow is a separate implementation with its own API, event contracts, tests and user interface.
