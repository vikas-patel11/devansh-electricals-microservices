import type { MetadataRoute } from "next";
import { SITE } from "@/lib/site";

export default function robots(): MetadataRoute.Robots {
  return {
    rules: {
      userAgent: "*",
      allow: "/",
      // Private, user-specific or operational areas.
      disallow: ["/admin", "/account", "/cart", "/checkout", "/api/"],
    },
    host: SITE.url,
  };
}
