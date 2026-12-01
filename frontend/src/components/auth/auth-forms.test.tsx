import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { LoginForm } from "@/components/auth/login-form";
import { RegisterForm } from "@/components/auth/register-form";
import { ApiError } from "@/lib/api/client";

const replace = vi.fn();
const login = vi.fn();
const register = vi.fn();

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace }),
}));

vi.mock("@/lib/auth/auth-context", () => ({
  useAuth: () => ({ login, register, status: "unauthenticated", user: null, logout: vi.fn() }),
}));

beforeEach(() => {
  replace.mockReset();
  login.mockReset();
  register.mockReset();
  window.history.replaceState(null, "", "/login");
});

describe("LoginForm", () => {
  it("validates before calling the API", async () => {
    render(<LoginForm />);

    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByText("Email is required.")).toBeInTheDocument();
    expect(screen.getByText("Password is required.")).toBeInTheDocument();
    expect(screen.getByLabelText("Email")).toHaveAttribute("aria-invalid", "true");
    expect(login).not.toHaveBeenCalled();
  });

  it("rejects a malformed email address", async () => {
    render(<LoginForm />);

    await userEvent.type(screen.getByLabelText("Email"), "not-an-email");
    await userEvent.type(screen.getByLabelText("Password"), "secret");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByText("Enter a valid email address.")).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });

  it("signs in and goes to the dashboard", async () => {
    login.mockResolvedValue(undefined);
    render(<LoginForm />);

    await userEvent.type(screen.getByLabelText("Email"), "dev@example.com");
    await userEvent.type(screen.getByLabelText("Password"), "correct-horse");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    await waitFor(() => expect(replace).toHaveBeenCalledWith("/dashboard"));
    expect(login).toHaveBeenCalledWith({ email: "dev@example.com", password: "correct-horse" });
  });

  it("returns to the page the user came from, but only within the site", async () => {
    login.mockResolvedValue(undefined);
    window.history.replaceState(null, "", "/login?next=%2Fhistory");
    const { unmount } = render(<LoginForm />);
    await userEvent.type(screen.getByLabelText("Email"), "dev@example.com");
    await userEvent.type(screen.getByLabelText("Password"), "correct-horse");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/history"));
    unmount();

    replace.mockReset();
    window.history.replaceState(null, "", "/login?next=https%3A%2F%2Fevil.example");
    render(<LoginForm />);
    await userEvent.type(screen.getByLabelText("Email"), "dev@example.com");
    await userEvent.type(screen.getByLabelText("Password"), "correct-horse");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/dashboard"));
  });

  it("shows the server's message when the credentials are wrong", async () => {
    login.mockRejectedValue(new ApiError(401, "INVALID_CREDENTIALS", "Incorrect email or password."));
    render(<LoginForm />);

    await userEvent.type(screen.getByLabelText("Email"), "dev@example.com");
    await userEvent.type(screen.getByLabelText("Password"), "wrong");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Incorrect email or password.");
    expect(replace).not.toHaveBeenCalled();
    // The form is usable again for another attempt.
    expect(screen.getByRole("button", { name: "Sign in" })).toBeEnabled();
  });

  it("shows a safe generic message for unexpected failures", async () => {
    login.mockRejectedValue(new Error("TypeError: x is undefined at auth.ts:42"));
    render(<LoginForm />);

    await userEvent.type(screen.getByLabelText("Email"), "dev@example.com");
    await userEvent.type(screen.getByLabelText("Password"), "secret");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Something went wrong. Please try again.");
  });
});

describe("RegisterForm", () => {
  async function fill(email: string, username: string, password: string) {
    await userEvent.type(screen.getByLabelText("Email"), email);
    await userEvent.type(screen.getByLabelText("Username"), username);
    await userEvent.type(screen.getByLabelText("Password"), password);
    await userEvent.click(screen.getByRole("button", { name: "Create account" }));
  }

  it("validates the username and password rules", async () => {
    render(<RegisterForm />);

    await fill("dev@example.com", "a b", "short");

    expect(await screen.findByText(/username may contain letters/i)).toBeInTheDocument();
    expect(screen.getByText("Password must be 8 to 72 characters.")).toBeInTheDocument();
    expect(register).not.toHaveBeenCalled();
  });

  it("creates the account and opens the workspace", async () => {
    register.mockResolvedValue(undefined);
    render(<RegisterForm />);

    await fill("dev@example.com", "dev_1", "correct-horse");

    await waitFor(() => expect(replace).toHaveBeenCalledWith("/analyze"));
    expect(register).toHaveBeenCalledWith({
      email: "dev@example.com",
      username: "dev_1",
      password: "correct-horse",
    });
  });

  it("puts a taken email next to the email field", async () => {
    register.mockRejectedValue(new ApiError(409, "EMAIL_TAKEN", "An account with this email already exists."));
    render(<RegisterForm />);

    await fill("dev@example.com", "dev_1", "correct-horse");

    expect(await screen.findByText("An account with this email already exists.")).toBeInTheDocument();
    expect(screen.getByLabelText("Email")).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByLabelText("Username")).not.toHaveAttribute("aria-invalid");
  });

  it("maps server-side field errors onto the matching fields", async () => {
    register.mockRejectedValue(
      new ApiError(400, "VALIDATION_FAILED", "The request contains invalid fields.", [
        { field: "username", message: "This username is not allowed." },
      ]),
    );
    render(<RegisterForm />);

    await fill("dev@example.com", "admin", "correct-horse");

    expect(await screen.findByText("This username is not allowed.")).toBeInTheDocument();
    expect(screen.getByLabelText("Username")).toHaveAttribute("aria-invalid", "true");
  });

  it("shows rate limiting as a form-level message", async () => {
    register.mockRejectedValue(new ApiError(429, "RATE_LIMITED", "Too many sign-up attempts. Please wait and try again."));
    render(<RegisterForm />);

    await fill("dev@example.com", "dev_1", "correct-horse");

    expect(await screen.findByText("Too many sign-up attempts. Please wait and try again.")).toBeInTheDocument();
  });
});
