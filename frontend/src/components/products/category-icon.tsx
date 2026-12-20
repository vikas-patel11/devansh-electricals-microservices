import { Cable, Cylinder, Fan, Lightbulb, Plug, ShieldCheck, Wrench, Zap } from "lucide-react";

type Kind = "cable" | "plug" | "light" | "fan" | "protection" | "pipe" | "fitting" | "other";

/** Classifies a category by its name (categories themselves come from Product Service). */
function kindOf(name: string): Kind {
  const n = name.toLowerCase();
  if (n.includes("wire") || n.includes("cable")) return "cable";
  if (n.includes("switch") || n.includes("socket")) return "plug";
  if (n.includes("led") || n.includes("light") || n.includes("bulb") || n.includes("lamp")) return "light";
  if (n.includes("fan")) return "fan";
  if (n.includes("mcb") || n.includes("rccb") || n.includes("breaker") || n.includes("protection")) return "protection";
  if (n.includes("pipe") || n.includes("pvc") || n.includes("conduit")) return "pipe";
  if (n.includes("fitting") || n.includes("accessor")) return "fitting";
  return "other";
}

/** A representative icon for a category — a static component (no component chosen during render). */
export function CategoryIcon({ name, className, strokeWidth }: { name: string; className?: string; strokeWidth?: number }) {
  const props = { className, strokeWidth, "aria-hidden": true } as const;
  switch (kindOf(name)) {
    case "cable":
      return <Cable {...props} />;
    case "plug":
      return <Plug {...props} />;
    case "light":
      return <Lightbulb {...props} />;
    case "fan":
      return <Fan {...props} />;
    case "protection":
      return <ShieldCheck {...props} />;
    case "pipe":
      return <Cylinder {...props} />;
    case "fitting":
      return <Wrench {...props} />;
    default:
      return <Zap {...props} />;
  }
}
