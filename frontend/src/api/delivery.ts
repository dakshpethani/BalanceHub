import { useQuery } from "@tanstack/react-query";
import { getJson } from "./client";

export function useDeliveryMode() {
  return useQuery({
    queryKey: ["account-delivery"],
    gcTime: 0,
    queryFn: async ({ signal }) => {
      const result = await getJson("/auth/recovery/mode", signal, "POST");
      if (result && typeof result === "object" && "mode" in result) {
        const { mode } = result;
        if (mode === "email" || mode === "test" || mode === "disabled")
          return mode;
      }
      throw new Error("Unknown account delivery mode");
    },
  });
}
