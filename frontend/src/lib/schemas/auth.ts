import { z } from "zod";

// Mirrors the Bean Validation rules on the backend so users get the same
// answer before and after the request is sent.
export const loginSchema = z.object({
  email: z.string().trim().min(1, "Email is required.").email("Enter a valid email address."),
  password: z.string().min(1, "Password is required.").max(72, "Password is too long."),
});

export const registerSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, "Email is required.")
    .max(254, "Email is too long.")
    .email("Enter a valid email address."),
  username: z
    .string()
    .trim()
    .min(3, "Username must be 3 to 40 characters.")
    .max(40, "Username must be 3 to 40 characters.")
    .regex(
      /^[A-Za-z0-9_.-]+$/,
      "Username may contain letters, numbers, dots, dashes and underscores.",
    ),
  password: z
    .string()
    .min(8, "Password must be 8 to 72 characters.")
    .max(72, "Password must be 8 to 72 characters."),
});

export type LoginValues = z.infer<typeof loginSchema>;
export type RegisterValues = z.infer<typeof registerSchema>;
