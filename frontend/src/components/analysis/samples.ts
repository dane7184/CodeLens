import type { Language } from "@/lib/constants";

/** Small examples with deliberate defects, for trying the analyzer. */
export const SAMPLES: Record<Language, { fileName: string; code: string }> = {
  JAVA: {
    fileName: "OrderService.java",
    code: `import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

public class OrderService {

    private final Connection connection;

    public OrderService(Connection connection) {
        this.connection = connection;
    }

    public ResultSet findOrders(String customerName) throws Exception {
        Statement statement = connection.createStatement();
        String sql = "SELECT * FROM orders WHERE customer = '" + customerName + "'";
        return statement.executeQuery(sql);
    }

    public boolean isPriority(String tier) {
        return tier == "gold";
    }

    public double averageTotal(List<Double> totals) {
        double sum = 0;
        for (double total : totals) {
            sum += total;
        }
        return sum / totals.size();
    }
}
`,
  },
  JAVASCRIPT: {
    fileName: "cart.js",
    code: `const PAYMENT_API_KEY = "live_key_9f8a7b6c5d4e3f2a1b0c";

async function fetchPrice(productId) {
  const response = await fetch("/api/prices/" + productId);
  return response.json();
}

async function cartTotal(productIds) {
  let total = 0;
  for (let i = 0; i <= productIds.length; i++) {
    const price = fetchPrice(productIds[i]);
    total += price.amount;
  }
  return total;
}

module.exports = { cartTotal, PAYMENT_API_KEY };
`,
  },
  TYPESCRIPT: {
    fileName: "profile.ts",
    code: `interface Profile {
  id: number;
  name: string;
  email: string;
}

export async function loadProfile(userId: number): Promise<Profile> {
  const response = await fetch(\`/api/users/\${userId}\`);
  const body = await response.json();
  return body as Profile;
}

export function initials(profile: Profile | null): string {
  const parts = profile!.name.split(" ");
  return parts.map((part) => part[0]).join("");
}
`,
  },
  PYTHON: {
    fileName: "report.py",
    code: `import json


def add_entry(entry, entries=[]):
    entries.append(entry)
    return entries


def load_config(path):
    handle = open(path)
    config = json.load(handle)
    return config


def average(values):
    return sum(values) / len(values)
`,
  },
  SQL: {
    fileName: "cleanup.sql",
    code: `SELECT *
FROM orders o
JOIN customers c ON c.id = o.customer_id
WHERE o.created_at > '2024-01-01';

UPDATE orders SET status = 'archived';

DELETE FROM sessions;
`,
  },
};
