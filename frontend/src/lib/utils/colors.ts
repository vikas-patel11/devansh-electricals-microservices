/**
 * Swatch colours for common product colour names (wires, switches, fans…).
 * Unknown names return null so the UI shows the name as text instead of a
 * guessed colour.
 */
const SWATCH: Record<string, string> = {
  red: "#dc2626",
  black: "#111827",
  blue: "#2563eb",
  green: "#16a34a",
  "yellow green": "#9acd32",
  "green yellow": "#9acd32",
  yellow: "#facc15",
  white: "#ffffff",
  "off white": "#f5f1e6",
  ivory: "#fffff0",
  cream: "#f5ecd5",
  beige: "#e8dcc4",
  grey: "#9ca3af",
  gray: "#9ca3af",
  silver: "#c0c4cc",
  brown: "#7c4a1e",
  orange: "#f97316",
  pink: "#ec4899",
  purple: "#9333ea",
  violet: "#7c3aed",
  gold: "#d4a017",
  golden: "#d4a017",
  copper: "#b87333",
  "rose gold": "#b76e79",
  wood: "#8b5a2b",
  walnut: "#5c4033",
  teak: "#a0522d",
  "matt black": "#1f1f1f",
};

/** Colours offered in the admin colour picker, in the order electrical products usually come in. */
export const COLOR_OPTIONS = [
  "Red",
  "Black",
  "Blue",
  "Green",
  "Yellow",
  "Yellow Green",
  "White",
  "Off White",
  "Ivory",
  "Grey",
  "Silver",
  "Brown",
  "Orange",
  "Gold",
  "Copper",
  "Rose Gold",
  "Pink",
  "Purple",
  "Matt Black",
  "Wood",
] as const;

export function swatchFor(name: string | null | undefined): string | null {
  if (!name) return null;
  const key = name.trim().toLowerCase().replace(/[-_/]+/g, " ").replace(/\s+/g, " ");
  return SWATCH[key] ?? null;
}

/** Light swatches need a visible border on white. */
export function isLightSwatch(hex: string): boolean {
  const n = parseInt(hex.slice(1), 16);
  const r = (n >> 16) & 255;
  const g = (n >> 8) & 255;
  const b = n & 255;
  return 0.299 * r + 0.587 * g + 0.114 * b > 200;
}
