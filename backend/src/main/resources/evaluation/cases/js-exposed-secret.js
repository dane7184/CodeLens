const PAYMENT_API_SECRET = "live_secret_4f9a8b7c6d5e4f3a2b1c0d9e";

async function chargeCard(amount, cardToken) {
  const response = await fetch("https://payments.example.com/v1/charges", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${PAYMENT_API_SECRET}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ amount, source: cardToken }),
  });
  return response.json();
}

module.exports = { chargeCard };
