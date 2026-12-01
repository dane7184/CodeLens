// Fixed lint configuration for code submitted to CodeLens.
//
// Only rules that work on a single file without type information are enabled,
// because submissions are isolated snippets with no project around them. The
// selection favors likely defects over style.
import tseslint from "typescript-eslint";

const defectRules = {
  "array-callback-return": "error",
  "eqeqeq": ["warn", "always", { null: "ignore" }],
  "no-async-promise-executor": "error",
  "no-await-in-loop": "warn",
  "no-cond-assign": "error",
  "no-constant-binary-expression": "error",
  "no-constant-condition": "error",
  "no-dupe-else-if": "error",
  "no-dupe-keys": "error",
  "no-duplicate-case": "error",
  "no-eval": "error",
  "no-fallthrough": "warn",
  "no-implied-eval": "error",
  "no-loss-of-precision": "error",
  "no-new-func": "error",
  "no-promise-executor-return": "error",
  "no-self-compare": "error",
  "no-unmodified-loop-condition": "error",
  "no-unreachable": "error",
  "no-unsafe-finally": "error",
  "no-unsafe-optional-chaining": "error",
  "require-atomic-updates": "warn",
  "require-await": "warn",
  "use-isnan": "error",
  "valid-typeof": "error",
};

export default [
  {
    files: ["**/*.js", "**/*.jsx", "**/*.mjs", "**/*.cjs"],
    languageOptions: {
      ecmaVersion: "latest",
      sourceType: "module",
      parserOptions: { ecmaFeatures: { jsx: true } },
    },
    linterOptions: { reportUnusedDisableDirectives: "off" },
    rules: { ...defectRules, "no-unused-vars": ["warn", { args: "none", vars: "local" }] },
  },
  {
    files: ["**/*.ts", "**/*.tsx", "**/*.mts", "**/*.cts"],
    languageOptions: {
      parser: tseslint.parser,
      ecmaVersion: "latest",
      sourceType: "module",
      parserOptions: { ecmaFeatures: { jsx: true } },
    },
    plugins: { "@typescript-eslint": tseslint.plugin },
    linterOptions: { reportUnusedDisableDirectives: "off" },
    rules: {
      ...defectRules,
      "@typescript-eslint/ban-ts-comment": "warn",
      "@typescript-eslint/consistent-type-assertions": [
        "warn",
        { assertionStyle: "as", objectLiteralTypeAssertions: "never" },
      ],
      "@typescript-eslint/no-explicit-any": "warn",
      "@typescript-eslint/no-non-null-assertion": "warn",
      "@typescript-eslint/no-unused-vars": ["warn", { args: "none", vars: "local" }],
    },
  },
];
