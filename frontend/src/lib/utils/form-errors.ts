import type { FieldValues, Path, UseFormSetError } from "react-hook-form";
import { toast } from "sonner";
import { ApiClientError } from "@/lib/api/client";

/**
 * Maps the backend's VALIDATION_ERROR field map onto form fields, and shows
 * everything else as a toast. Returns the message for inline display.
 */
export function applyServerErrors<T extends FieldValues>(error: unknown, setError?: UseFormSetError<T>): string {
  if (error instanceof ApiClientError) {
    if (error.fieldErrors && setError) {
      for (const [field, message] of Object.entries(error.fieldErrors)) {
        setError(field as Path<T>, { type: "server", message });
      }
      return error.message;
    }
    toast.error(error.message);
    return error.message;
  }
  const message = "Something went wrong. Please try again.";
  toast.error(message);
  return message;
}
