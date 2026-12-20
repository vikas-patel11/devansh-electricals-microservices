/**
 * An image reference an admin can enter: either a full http(s) URL (any CDN),
 * or a path to a file under /public served by this site, e.g.
 * /images/categories/fans_and_coolers/ventilation_fans/cromptontransair.webp
 */
const FULL_URL = /^https?:\/\/\S+$/i;
const SITE_PATH = /^\/[\w\-./]+\.(png|jpe?g|webp|svg|gif|avif)$/i;

export const IMAGE_REF_MESSAGE = "Enter a full image URL (https://…) or a site path like /images/logo.png";

export function isImageRef(value: string): boolean {
  const v = value.trim();
  return FULL_URL.test(v) || (SITE_PATH.test(v) && !v.includes(".."));
}
