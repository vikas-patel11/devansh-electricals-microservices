"use client";

import { useState } from "react";
import { ProductImage } from "@/components/common/product-image";
import { cn } from "@/lib/utils";

export function ProductGallery({ images, name }: { images: string[]; name: string }) {
  const [index, setIndex] = useState(0);
  const current = images[index];

  return (
    <div className="space-y-3">
      <ProductImage src={current} alt={name} priority className="rounded-xl border border-line" sizes="(min-width: 1024px) 45vw, 100vw" />
      {images.length > 1 && (
        <ul className="grid grid-cols-5 gap-2" aria-label="Product images">
          {images.map((src, i) => (
            <li key={src}>
              <button
                type="button"
                onClick={() => setIndex(i)}
                aria-label={`Show image ${i + 1} of ${images.length}`}
                aria-pressed={i === index}
                className={cn("block w-full rounded-lg ring-2 ring-transparent transition", i === index ? "ring-navy" : "hover:ring-line")}
              >
                <ProductImage src={src} alt="" sizes="96px" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
