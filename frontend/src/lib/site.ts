/** Brand copy and site-wide constants, in one place. */
export const SITE = {
  name: "Devansh Electricals",
  shortName: "Devansh",
  url: process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000",
  tagline: "Quality | Trust | Service",
  secondaryTagline: "Powering your life, lighting your world.",
  headline: "Everything Electrical. One Trusted Store.",
  description:
    "Discover quality electrical products, trusted brands, and reliable solutions for every home and business.",
  logo: "/images/devansh-logo.png",
} as const;
