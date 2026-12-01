const PAYMENT_API_SECRET = process.env.PAYMENT_API_SECRET;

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
