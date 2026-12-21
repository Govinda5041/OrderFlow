"use strict";

const $ = selector => document.querySelector(selector);
const money = amount => "₹" + amount.toLocaleString("en-IN");
const stages = {
  SUBMITTED: "Submitted", RESERVED: "Reserved", PAID: "Paid",
  SOLD_OUT: "Sold out", DECLINED: "Declined", CANCELLED: "Cancelled"
};
const drawings = {
  NOTE: '<rect x="10" y="5" width="23" height="30" rx="3" fill="#b7baf0"/><path d="M16 5v30M7 11h6M7 17h6M7 23h6M7 29h6M21 13h7"/>',
  PEN: '<path d="M7 33l2-9L27 6q3-3 6 0t0 6L15 30z" fill="#ffd16c"/><path d="m9 24 6 6M23 10l6 6M30 15l3 3-8 8M7 33l4-4"/>',
  BAG: '<path d="M8 13h24l2 22H6z" fill="#f9ad92"/><path d="M14 17v-7a6 6 0 0 1 12 0v7M16 24q4 6 8 0"/>'
};
const items = {};
let session, pending, selected, timer;
let page = 0, revision = 0, sending = false;

async function fetchApi(path, options = {}) {
  const response = await fetch("/api/" + path, options);
  if (response.status === 401 || response.status === 403) {
    location.replace("/login");
    throw new Error("Sign in again.");
  }
  if (!response.ok) throw new Error("Request failed (" + response.status + "). Please retry.");
  return response;
}

async function request(path, options) {
  const response = await fetchApi(path, options);
  return response.json();
}

function renderBasket() {
  let total = 0;
  for (const product of session.products) {
    const quantity = items[product.sku] || 0;
    const row = document.getElementById(product.sku);
    row.querySelector("output").value = quantity;
    const [minus, plus] = row.querySelectorAll("button");
    minus.disabled = sending || quantity === 0;
    plus.disabled = sending || quantity === 20;
    total += quantity * product.price;
  }
  $("#amount").textContent = money(total);
  $("#send").disabled = sending || !total;
  $("#decline").disabled = sending;
}

function addProduct(product) {
  const row = $("#product").content.firstElementChild.cloneNode(true);
  const {sku, name, price} = product;
  row.id = sku;
  const art = row.querySelector(".art");
  art.classList.add(sku);
  art.innerHTML = '<svg viewBox="0 0 40 40" stroke="#273c40" stroke-width="2" fill="none" stroke-linejoin="round" stroke-linecap="round">' + drawings[sku] + '</svg>';
  row.querySelector("strong").textContent = name;
  row.querySelector("small").textContent = money(price) + " each";
  row.querySelectorAll("button").forEach((button, i) => {
    button.setAttribute("aria-label", (i ? "Add " : "Remove ") + name);
    button.onclick = () => {
      items[sku] = (items[sku] || 0) + (i ? 1 : -1);
      if (!items[sku]) delete items[sku];
      renderBasket();
    };
  });
  $("#products").append(row);
}

function describe(order) {
  return session.products.filter(p => order.items[p.sku])
    .map(p => order.items[p.sku] + " × " + p.name).join(", ");
}

function showReceipt({order, history}) {
  const timeline = $("#timeline");
  timeline.innerHTML = '<div class="row"><strong></strong><b></b></div><small></small><ol></ol>';
  timeline.querySelector("strong").textContent = "#" + order.id.slice(0, 8);
  timeline.querySelector("b").textContent = money(order.total);
  timeline.querySelector("small").textContent = describe(order);
  for (const step of history) {
    const li = document.createElement("li");
    li.className = "row";
    li.innerHTML = "<span></span><time></time>";
    li.querySelector("span").textContent = step.stage === "CANCELLED"
      ? "Cancelled · stock returned" : stages[step.stage];
    li.querySelector("time").textContent = new Date(step.recordedAt).toLocaleTimeString();
    timeline.querySelector("ol").append(li);
  }
}

function showHistory(orders, hasMore) {
  const list = $("#history");
  list.replaceChildren();
  if (!orders.length) {
    list.innerHTML = '<div class="empty"><img src="/mark.svg" alt=""><h3>No orders yet</h3><p class="muted">Place an order to see its progress here.</p></div>';
  }
  for (const order of orders) {
    const row = document.createElement("button");
    row.className = "row item";
    row.setAttribute("aria-pressed", order.id === selected);
    row.innerHTML = '<div class="description"><strong></strong><small></small></div><span class="badge"></span><b></b>';
    row.querySelector("strong").textContent = "#" + order.id.slice(0, 8);
    row.querySelector("small").textContent = new Date(order.createdAt).toLocaleString();
    row.querySelector(".badge").textContent = stages[order.stage];
    row.querySelector(".badge").classList.add(order.stage);
    row.querySelector("b").textContent = money(order.total);
    row.onclick = () => { selected = order.id; refresh(); };
    list.append(row);
  }
  $(".pages").hidden = !page && !hasMore;
  $("#back").disabled = !page;
  $("#more").disabled = !hasMore;
  $("#page").textContent = "Page " + (page + 1);
}

async function refresh() {
  const current = ++revision;
  clearTimeout(timer);
  try {
    const response = await fetchApi("orders?page=" + page);
    const orders = await response.json();
    if (current !== revision) return;
    if (!orders.length && page > 0) return changePage(-1);
    if (!orders.some(o => o.id === selected)) selected = orders[0]?.id;
    showHistory(orders, response.headers.get("X-Has-More") === "true");
    if (selected) {
      const receipt = await request("orders/" + selected);
      if (current !== revision) return;
      showReceipt(receipt);
    } else $("#timeline").replaceChildren();
    if (orders.some(o => ["SUBMITTED", "RESERVED", "DECLINED"].includes(o.stage))) {
      timer = setTimeout(refresh, 1200);
    }
  } catch (error) {
    $("#error").textContent = "History unavailable. Use Refresh to try again.";
  }
}

function changePage(delta) {
  page += delta;
  selected = null;
  return refresh();
}

async function checkout() {
  sending = true;
  renderBasket();
  $("#error").textContent = "";
  const body = JSON.stringify({items, simulateDecline: $("#decline").checked});
  // Preserve the key after a lost HTTP response so the same basket can be retried.
  if (pending?.body !== body) pending = {body, key: crypto.randomUUID()};
  try {
    const result = await request("orders", {
      method: "POST", body,
      headers: {"Content-Type": "application/json", "Idempotency-Key": pending.key, "X-CSRF-TOKEN": session.csrf}
    });
    pending = null;
    selected = result.id;
    page = 0;
    await refresh();
  } catch (error) {
    $("#error").textContent = error.message;
  } finally {
    sending = false;
    renderBasket();
  }
}

async function start() {
  session = await request("session");
  $("#buyer").textContent = session.buyer;
  $("#logout-token").value = session.csrf;
  session.products.forEach(addProduct);
  items.NOTE = 1;
  renderBasket();
  $("#send").onclick = checkout;
  $("#back").onclick = () => changePage(-1);
  $("#more").onclick = () => changePage(1);
  $("#refresh").onclick = () => { $("#error").textContent = ""; refresh(); };
  await refresh();
}
start().catch(error => { $("#error").textContent = error.message; });
