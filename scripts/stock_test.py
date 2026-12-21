"""Optional one-shot test. Requires and consumes all eight demo totes."""
from concurrent.futures import ThreadPoolExecutor
import json
import time
import uuid

from smoke import Shopper, check_order


def wait_for_outcomes(shopper, ids):
    for _ in range(60):
        orders = json.loads(shopper.call("/api/orders"))
        results = [order["stage"] for order in orders if order["id"] in ids]
        if len(results) == len(ids) and all(s in {"PAID", "SOLD_OUT"} for s in results):
            return results
        time.sleep(0.4)
    raise AssertionError("Orders did not finish. Check the worker logs.")


def main():
    buyers = [Shopper("ravi") for _ in range(10)]
    # Reserve the entire supply, decline it, then prove all eight units are available.
    check_order(buyers[0], Shopper("asha"), {"BAG": 8}, True,
                ["SUBMITTED", "RESERVED", "DECLINED", "CANCELLED"])
    with ThreadPoolExecutor(max_workers=len(buyers)) as pool:
        shared = str(uuid.uuid4())
        replies = list(pool.map(lambda b: b.submit({"BAG": 9}, shared), buyers))
        assert len(set(replies)) == 1, "A retried checkout created more than one order"
        print("Ten requests with a shared key returned one order ID")
        ids = set(pool.map(lambda b: b.submit({"BAG": 1}, str(uuid.uuid4())), buyers))
    assert len(ids) == len(buyers)
    outcomes = wait_for_outcomes(buyers[0], ids)
    assert outcomes.count("PAID") == 8 and outcomes.count("SOLD_OUT") == 2, outcomes
    print("Ten competing checkouts produced eight paid orders and two stock rejections")


if __name__ == "__main__":
    main()
