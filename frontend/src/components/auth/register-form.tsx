"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useForm } from "react-hook-form";

import { FormField, fieldAria } from "@/components/shared/form-field";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ApiError, errorMessage } from "@/lib/api/client";
import { useAuth } from "@/lib/auth/auth-context";
import { safeNextPath } from "@/lib/auth/redirect";
import { registerSchema, type RegisterValues } from "@/lib/schemas/auth";

const PASSWORD_HINT = "At least 8 characters.";

export function RegisterForm() {
  const router = useRouter();
  const { register: registerAccount } = useAuth();
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { email: "", username: "", password: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      await registerAccount(values);
      router.replace(safeNextPath(window.location.search, "/analyze"));
    } catch (error) {
      if (error instanceof ApiError) {
        // Put server-side answers next to the field they are about.
        if (error.code === "EMAIL_TAKEN") return setError("email", { message: error.message });
        if (error.code === "USERNAME_TAKEN") return setError("username", { message: error.message });
        const known = ["email", "username", "password"] as const;
        const fieldErrors = error.details.filter((detail) =>
          (known as readonly string[]).includes(detail.field),
        );
        if (fieldErrors.length > 0) {
          for (const detail of fieldErrors) {
            setError(detail.field as (typeof known)[number], { message: detail.message });
          }
          return;
        }
      }
      setFormError(errorMessage(error));
    }
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      {formError && (
        <Alert variant="destructive">
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <FormField id="email" label="Email" error={errors.email?.message}>
        <Input
          type="email"
          autoComplete="email"
          placeholder="you@example.com"
          {...fieldAria("email", errors.email?.message)}
          {...register("email")}
        />
      </FormField>

      <FormField id="username" label="Username" error={errors.username?.message}>
        <Input
          autoComplete="username"
          {...fieldAria("username", errors.username?.message)}
          {...register("username")}
        />
      </FormField>

      <FormField
        id="password"
        label="Password"
        error={errors.password?.message}
        hint={PASSWORD_HINT}
      >
        <Input
          type="password"
          autoComplete="new-password"
          {...fieldAria("password", errors.password?.message, PASSWORD_HINT)}
          {...register("password")}
        />
      </FormField>

      <Button type="submit" size="lg" disabled={isSubmitting} className="mt-1">
        {isSubmitting && <Loader2 className="animate-spin" aria-hidden="true" />}
        {isSubmitting ? "Creating account…" : "Create account"}
      </Button>

      <p className="text-center text-sm text-muted-foreground">
        Already have an account?{" "}
        <Link href="/login" className="text-foreground underline underline-offset-4">
          Sign in
        </Link>
      </p>
    </form>
  );
}
